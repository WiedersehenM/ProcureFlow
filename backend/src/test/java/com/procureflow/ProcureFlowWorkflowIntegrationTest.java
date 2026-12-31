package com.procureflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureflow.common.BusinessException;
import com.procureflow.dto.approval.ApprovalDecisionRequest;
import com.procureflow.gateway.GatewayQueryResponse;
import com.procureflow.gateway.GatewaySubmitResponse;
import com.procureflow.gateway.PaymentGatewayException;
import com.procureflow.gateway.PaymentInstruction;
import com.procureflow.security.AuthUser;
import com.procureflow.security.UserDetailsServiceImpl;
import com.procureflow.service.ApprovalService;
import com.procureflow.service.ReconcileService;
import com.procureflow.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProcureFlowWorkflowIntegrationTest extends IntegrationTestSupport {

    @Autowired
    UserDetailsServiceImpl userDetailsService;

    @Autowired
    ApprovalService approvalService;

    @Autowired
    ReconcileService reconcileService;

    private void gatewayAccepts() {
        when(gatewayClient.submit(any(PaymentInstruction.class))).thenAnswer(invocation -> {
            PaymentInstruction instruction = invocation.getArgument(0);
            return new GatewaySubmitResponse(instruction.paymentNo(), "PROCESSING", "accepted");
        });
    }

    @Test
    void fullProcurementToPaymentHappyPathWithCallbackIdempotency() throws Exception {
        gatewayAccepts();
        String applicant = login("zhangsan");
        String manager = login("lisi");
        String reviewer = login("finance");
        String cashier = login("cashier");

        Map<String, Object> payload = draftPayload("研发测试服务器与配件采购", 2500.00);
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(Map.of("itemName", "应用服务器", "specification", "8 核 16G", "unit", "台", "quantity", 2, "unitPrice", 2500.00));
        items.add(Map.of("itemName", "测试终端配件", "specification", "内存与扩展坞套装", "unit", "套", "quantity", 1.5, "unitPrice", 666.67));
        payload.put("items", items);
        JsonNode draft = ok(HttpMethod.POST, "/api/requests", applicant, payload);
        long requestId = draft.path("id").asLong();
        String requestNo = draft.path("requestNo").asText();
        assertThat(requestNo).startsWith("PR");
        assertThat(draft.path("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.path("totalAmount").decimalValue()).isEqualByComparingTo("6000.01");
        assertThat(draft.path("items").get(1).path("subtotal").decimalValue()).isEqualByComparingTo("1000.01");
        assertThat(draft.path("allowedActions").toString()).contains("EDIT", "SUBMIT");
        assertThat(draft.path("version").asInt()).isZero();

        payload.put("title", "研发测试服务器与测试终端配件采购");
        payload.put("version", 0);
        JsonNode edited = ok(HttpMethod.PUT, "/api/requests/" + requestId, applicant, payload);
        assertThat(edited.path("version").asInt()).isEqualTo(1);
        assertThat(edited.path("title").asText()).contains("测试终端");
        ApiResult staleEdit = call(HttpMethod.PUT, "/api/requests/" + requestId, applicant, payload);
        assertThat(staleEdit.status()).isEqualTo(409);

        JsonNode submitted = submit(applicant, requestId, 1);
        assertThat(submitted.path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(submitted.path("version").asInt()).isEqualTo(2);
        assertThat(submitted.path("submissionRound").asInt()).isEqualTo(1);
        assertThat(submitted.path("currentNodeName").asText()).isEqualTo("部门负责人审批");
        assertThat(submitted.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("常规采购审批");
        assertThat(submitted.path("ruleSnapshot").path("ruleVersion").asInt()).isEqualTo(1);
        assertThat(submitted.path("ruleSnapshot").path("nodes")).hasSize(2);
        assertThat(submitted.path("allowedActions").toString()).contains("WITHDRAW").doesNotContain("APPROVE");

        long managerTaskId = findTaskId(submitted, "部门负责人审批");
        JsonNode managerTodo = todo(manager);
        assertThat(managerTodo.path("total").asLong()).isEqualTo(1);
        assertThat(managerTodo.path("items").get(0).path("id").asLong()).isEqualTo(managerTaskId);
        assertThat(todo(reviewer).path("total").asLong()).isZero();

        // An employee cannot reach the approval endpoint, and a finance reviewer cannot approve the manager node.
        assertThat(call(HttpMethod.POST, "/api/approvals/tasks/" + managerTaskId + "/decision", applicant,
                decision("APPROVE", 2, "越权审批")).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/approvals/tasks/" + managerTaskId + "/decision", reviewer,
                decision("APPROVE", 2, "越级审批")).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/approvals/tasks/" + managerTaskId + "/decision", manager,
                decision("APPROVE", 1, "旧版本")).status()).isEqualTo(409);

        JsonNode afterManager = ok(HttpMethod.POST, "/api/approvals/tasks/" + managerTaskId + "/decision", manager,
                decision("APPROVE", 2, "预算内，同意采购"));
        assertThat(afterManager.path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(afterManager.path("currentNodeName").asText()).isEqualTo("财务复核");
        assertThat(afterManager.path("version").asInt()).isEqualTo(3);
        assertThat(detail(applicant, requestId).path("allowedActions").toString()).contains("WITHDRAW");
        assertThat(todo(manager).path("total").asLong()).isZero();
        JsonNode reviewerTodo = todo(reviewer);
        assertThat(reviewerTodo.path("total").asLong()).isEqualTo(1);
        long reviewerTaskId = reviewerTodo.path("items").get(0).path("id").asLong();

        JsonNode approved = ok(HttpMethod.POST, "/api/approvals/tasks/" + reviewerTaskId + "/decision", reviewer,
                decision("APPROVE", 3, "票据与预算核对无误"));
        assertThat(approved.path("status").asText()).isEqualTo("APPROVED");
        assertThat(approved.path("version").asInt()).isEqualTo(4);
        assertThat(approved.path("approvedAt").isNull()).isFalse();
        assertThat(approved.path("approvalRecords")).hasSize(2);
        assertThat(approved.path("allowedActions").toString()).doesNotContain("APPROVE", "WITHDRAW");

        // Finance reviewer can view the approved payment stage but cannot execute payments.
        assertThat(call(HttpMethod.POST, "/api/payments/requests/" + requestId, reviewer, null).status()).isEqualTo(403);
        ApiResult initiatedResult = call(HttpMethod.POST, "/api/payments/requests/" + requestId, cashier, null);
        assertThat(initiatedResult.status()).isEqualTo(200);
        JsonNode initiated = initiatedResult.data();
        String paymentNo = initiated.path("paymentNo").asText();
        assertThat(paymentNo).startsWith("PAY");
        assertThat(initiated.path("status").asText()).isEqualTo("PROCESSING");
        assertThat(initiated.path("attemptNo").asInt()).isEqualTo(1);
        assertThat(initiated.path("maxAttempts").asInt()).isEqualTo(3);
        verify(gatewayClient, times(1)).submit(any(PaymentInstruction.class));

        JsonNode paying = detail(cashier, requestId);
        assertThat(paying.path("status").asText()).isEqualTo("PAYING");
        assertThat(paying.path("payment").path("paymentNo").asText()).isEqualTo(paymentNo);
        assertThat(paying.path("allowedActions").toString()).contains("SYNC");

        ApiResult paidCallback = sendSignedCallback(callbackPayload("evt-happy-1", paymentNo, requestNo,
                "SUCCESS", new BigDecimal("6000.01"), 1));
        assertThat(paidCallback.status()).isEqualTo(200);
        assertThat(paidCallback.data().path("status").asText()).isEqualTo("PROCESSED");
        JsonNode paid = detail(cashier, requestId);
        assertThat(paid.path("status").asText()).isEqualTo("PAID");
        assertThat(paid.path("paidAt").isNull()).isFalse();
        assertThat(paid.path("version").asInt()).isEqualTo(6);
        assertThat(paid.path("payment").path("status").asText()).isEqualTo("SUCCESS");
        assertThat(paid.path("timeline").toString()).contains("PAYMENT_SUCCESS", "APPROVAL_APPROVED", "REQUEST_SUBMITTED");

        ApiResult duplicate = sendSignedCallback(callbackPayload("evt-happy-1", paymentNo, requestNo,
                "SUCCESS", new BigDecimal("6000.01"), 1));
        assertThat(duplicate.status()).isEqualTo(200);
        assertThat(duplicate.data().path("status").asText()).isEqualTo("DUPLICATE");
        assertThat(detail(cashier, requestId).path("version").asInt()).isEqualTo(6);

        // An older failure for the same attempt arriving after success must not roll back terminal state.
        Map<String, Object> staleFailure = callbackPayload("evt-happy-late-failure", paymentNo, requestNo,
                "FAILED", new BigDecimal("6000.01"), 1);
        staleFailure.put("failureReason", "迟到的失败通知");
        ApiResult late = sendSignedCallback(staleFailure);
        assertThat(late.status()).isEqualTo(200);
        assertThat(late.data().path("status").asText()).isEqualTo("IGNORED");
        JsonNode stillPaid = detail(cashier, requestId);
        assertThat(stillPaid.path("status").asText()).isEqualTo("PAID");
        assertThat(stillPaid.path("payment").path("status").asText()).isEqualTo("SUCCESS");
        assertThat(stillPaid.path("version").asInt()).isEqualTo(6);
        assertThat(stillPaid.path("timeline").toString()).doesNotContain("迟到的失败通知");

        JsonNode callbacks = ok(HttpMethod.GET, "/api/payments/" + paymentNo + "/callbacks", cashier, null);
        assertThat(callbacks.toString()).contains("PROCESSED", "DUPLICATE", "IGNORED");
    }

    @Test
    void withdrawCancelsTaskAndBlocksStaleApproval() throws Exception {
        String applicant = login("zhangsan");
        String manager = login("lisi");
        JsonNode draft = createDraft(applicant, "办公显示器采购", 1800.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        int pendingVersion = submitted.path("version").asInt();
        long taskId = findTaskId(submitted, "部门负责人审批");
        assertThat(submitted.path("allowedActions").toString()).contains("WITHDRAW");

        JsonNode withdrawn = ok(HttpMethod.POST, "/api/requests/" + requestId + "/withdraw", applicant,
                Map.of("version", pendingVersion));
        assertThat(withdrawn.path("status").asText()).isEqualTo("WITHDRAWN");
        assertThat(withdrawn.path("version").asInt()).isEqualTo(pendingVersion + 1);
        assertThat(withdrawn.path("tasks").get(0).path("status").asText()).isEqualTo("CANCELLED");
        assertThat(withdrawn.path("allowedActions")).isEmpty();
        assertThat(todo(manager).path("total").asLong()).isZero();
        ApiResult staleApproval = call(HttpMethod.POST, "/api/approvals/tasks/" + taskId + "/decision", manager,
                decision("APPROVE", pendingVersion, "尝试审批已撤回申请"));
        assertThat(staleApproval.status()).isEqualTo(409);
        assertThat(call(HttpMethod.POST, "/api/requests/" + requestId + "/withdraw", applicant,
                Map.of("version", pendingVersion + 1)).status()).isEqualTo(409);
        assertThat(detail(applicant, requestId).path("status").asText()).isEqualTo("WITHDRAWN");
    }

    @Test
    void returnEditResubmitKeepsRoundsAndFinalApproval() throws Exception {
        String applicant = login("zhangsan");
        String manager = login("lisi");
        JsonNode draft = createDraft(applicant, "年度团队建设与培训服务采购", 6800.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        assertThat(submitted.path("ruleSnapshot").path("nodes")).hasSize(2);
        long firstTaskId = findTaskId(submitted, "部门负责人审批");
        assertThat(call(HttpMethod.POST, "/api/approvals/tasks/" + firstTaskId + "/decision", manager,
                decision("RETURN", submitted.path("version").asInt(), "")).status()).isEqualTo(400);
        JsonNode returned = ok(HttpMethod.POST, "/api/approvals/tasks/" + firstTaskId + "/decision", manager,
                decision("RETURN", submitted.path("version").asInt(), "请补充培训人数并核实预算"));
        assertThat(returned.path("status").asText()).isEqualTo("RETURNED");
        assertThat(detail(applicant, requestId).path("allowedActions").toString()).contains("EDIT", "RESUBMIT");
        assertThat(returned.path("approvalRecords")).hasSize(1);
        assertThat(returned.path("approvalRecords").get(0).path("action").asText()).isEqualTo("RETURN");
        assertThat(returned.path("tasks").get(0).path("status").asText()).isEqualTo("RETURNED");
        assertThat(returned.path("tasks").get(1).path("status").asText()).isEqualTo("CANCELLED");

        Map<String, Object> revised = draftPayload("年度团队建设与培训服务采购（修订）", 3200.00);
        revised.put("version", returned.path("version").asInt());
        JsonNode edited = ok(HttpMethod.PUT, "/api/requests/" + requestId, applicant, revised);
        assertThat(edited.path("status").asText()).isEqualTo("RETURNED");
        assertThat(edited.path("version").asInt()).isEqualTo(returned.path("version").asInt() + 1);
        assertThat(edited.path("totalAmount").decimalValue()).isEqualByComparingTo("3200.00");

        JsonNode resubmitted = submit(applicant, requestId, edited.path("version").asInt());
        assertThat(resubmitted.path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(resubmitted.path("submissionRound").asInt()).isEqualTo(2);
        assertThat(resubmitted.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("日常小额采购");
        assertThat(resubmitted.path("ruleSnapshot").path("nodes")).hasSize(1);
        assertThat(resubmitted.path("tasks")).hasSize(3);
        assertThat(resubmitted.path("timeline").toString()).contains("APPROVAL_RETURNED", "REQUEST_RESUBMITTED");
        long secondTaskId = findTaskId(resubmitted, "部门负责人审批");
        assertThat(secondTaskId).isNotEqualTo(firstTaskId);

        JsonNode approved = ok(HttpMethod.POST, "/api/approvals/tasks/" + secondTaskId + "/decision", manager,
                decision("APPROVE", resubmitted.path("version").asInt(), "补充信息完整，同意"));
        assertThat(approved.path("status").asText()).isEqualTo("APPROVED");
        assertThat(approved.path("approvalRecords")).hasSize(2);
        assertThat(approved.path("approvalRecords").get(0).path("roundNo").asInt()).isEqualTo(1);
        assertThat(approved.path("approvalRecords").get(1).path("roundNo").asInt()).isEqualTo(2);
        assertThat(approved.path("tasks")).hasSize(3);
    }

    @Test
    void rejectRequiresCommentAndIsTerminal() throws Exception {
        String applicant = login("zhangsan");
        String manager = login("lisi");
        JsonNode draft = createDraft(applicant, "不符合实际的采购", 1000.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        long taskId = findTaskId(submitted, "部门负责人审批");
        ApiResult emptyComment = call(HttpMethod.POST, "/api/approvals/tasks/" + taskId + "/decision", manager,
                decision("REJECT", submitted.path("version").asInt(), " "));
        assertThat(emptyComment.status()).isEqualTo(400);
        JsonNode rejected = ok(HttpMethod.POST, "/api/approvals/tasks/" + taskId + "/decision", manager,
                decision("REJECT", submitted.path("version").asInt(), "现有设备仍可使用，暂不采购"));
        assertThat(rejected.path("status").asText()).isEqualTo("REJECTED");
        assertThat(rejected.path("allowedActions")).isEmpty();
        assertThat(call(HttpMethod.POST, "/api/requests/" + requestId + "/submit", applicant,
                Map.of("version", rejected.path("version").asInt())).status()).isEqualTo(409);
        assertThat(call(HttpMethod.PUT, "/api/requests/" + requestId, applicant,
                Map.of("version", rejected.path("version").asInt())).status()).isEqualTo(400);
    }

    @Test
    void paymentFailureRetryIgnoresStaleAttemptAndCapsMaxAttempts() throws Exception {
        gatewayAccepts();
        String applicant = login("zhangsan");
        String manager = login("lisi");
        String cashier = login("cashier");
        JsonNode draft = createDraft(applicant, "出纳付款重试测试采购", 1200.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        String requestNo = submitted.path("requestNo").asText();
        JsonNode approved = ok(HttpMethod.POST, "/api/approvals/tasks/" + findTaskId(submitted, "部门负责人审批") + "/decision",
                manager, decision("APPROVE", submitted.path("version").asInt(), "同意"));
        assertThat(approved.path("status").asText()).isEqualTo("APPROVED");
        JsonNode payment = ok(HttpMethod.POST, "/api/payments/requests/" + requestId, cashier, null);
        String paymentNo = payment.path("paymentNo").asText();

        Map<String, Object> fail1 = callbackPayload("evt-retry-fail-1", paymentNo, requestNo, "FAILED", new BigDecimal("1200.00"), 1);
        fail1.put("failureCode", "CHANNEL_BUSY");
        fail1.put("failureReason", "银行通道繁忙（模拟）");
        assertThat(sendSignedCallback(fail1).data().path("status").asText()).isEqualTo("PROCESSED");
        JsonNode failed = detail(cashier, requestId);
        assertThat(failed.path("status").asText()).isEqualTo("PAYMENT_FAILED");
        assertThat(failed.path("payment").path("status").asText()).isEqualTo("FAILED");
        assertThat(failed.path("payment").path("attemptNo").asInt()).isEqualTo(1);
        assertThat(failed.path("payment").path("failureReason").asText()).contains("银行通道繁忙");
        assertThat(failed.path("allowedActions").toString()).contains("RETRY");

        JsonNode retried = ok(HttpMethod.POST, "/api/payments/" + paymentNo + "/retry", cashier, null);
        assertThat(retried.path("status").asText()).isEqualTo("PROCESSING");
        assertThat(retried.path("attemptNo").asInt()).isEqualTo(2);
        assertThat(retried.path("lastError").isNull()).isTrue();
        verify(gatewayClient, times(2)).submit(any(PaymentInstruction.class));
        assertThat(detail(cashier, requestId).path("status").asText()).isEqualTo("PAYING");

        // A late failure from attempt 1 must not affect attempt 2.
        Map<String, Object> stale = callbackPayload("evt-retry-stale-attempt1", paymentNo, requestNo, "FAILED",
                new BigDecimal("1200.00"), 1);
        assertThat(sendSignedCallback(stale).data().path("status").asText()).isEqualTo("IGNORED");
        JsonNode stillPaying = detail(cashier, requestId);
        assertThat(stillPaying.path("status").asText()).isEqualTo("PAYING");
        assertThat(stillPaying.path("payment").path("attemptNo").asInt()).isEqualTo(2);

        Map<String, Object> fail2 = callbackPayload("evt-retry-fail-2", paymentNo, requestNo, "FAILED", new BigDecimal("1200.00"), 2);
        fail2.put("failureCode", "CHANNEL_BUSY");
        fail2.put("failureReason", "银行通道再次繁忙（模拟）");
        assertThat(sendSignedCallback(fail2).data().path("status").asText()).isEqualTo("PROCESSED");
        ok(HttpMethod.POST, "/api/payments/" + paymentNo + "/retry", cashier, null);
        Map<String, Object> fail3 = callbackPayload("evt-retry-fail-3", paymentNo, requestNo, "FAILED", new BigDecimal("1200.00"), 3);
        fail3.put("failureReason", "第三次尝试失败（模拟）");
        assertThat(sendSignedCallback(fail3).data().path("status").asText()).isEqualTo("PROCESSED");
        JsonNode exhausted = detail(cashier, requestId);
        assertThat(exhausted.path("status").asText()).isEqualTo("PAYMENT_FAILED");
        assertThat(exhausted.path("payment").path("attemptNo").asInt()).isEqualTo(3);
        assertThat(exhausted.path("allowedActions").toString()).doesNotContain("RETRY");
        ApiResult tooMany = call(HttpMethod.POST, "/api/payments/" + paymentNo + "/retry", cashier, null);
        assertThat(tooMany.status()).isEqualTo(409);
        assertThat(tooMany.message()).contains("最大重试次数");
        verify(gatewayClient, times(3)).submit(any(PaymentInstruction.class));
    }

    @Test
    void rejectedAndMismatchedCallbacksNeverChangeState() throws Exception {
        gatewayAccepts();
        String applicant = login("zhangsan");
        String manager = login("lisi");
        String cashier = login("cashier");
        JsonNode draft = createDraft(applicant, "回调安全校验测试采购", 1500.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        String requestNo = submitted.path("requestNo").asText();
        ok(HttpMethod.POST, "/api/approvals/tasks/" + findTaskId(submitted, "部门负责人审批") + "/decision", manager,
                decision("APPROVE", submitted.path("version").asInt(), "同意"));
        JsonNode payment = ok(HttpMethod.POST, "/api/payments/requests/" + requestId, cashier, null);
        String paymentNo = payment.path("paymentNo").asText();

        String raw = objectMapper.writeValueAsString(callbackPayload("evt-bad-signature", paymentNo, requestNo,
                "SUCCESS", new BigDecimal("1500.00"), 1));
        String timestamp = String.valueOf(System.currentTimeMillis());
        ApiResult badSignature = callback(raw, "deadbeef", timestamp);
        assertThat(badSignature.status()).isEqualTo(401);
        assertThat(detail(cashier, requestId).path("status").asText()).isEqualTo("PAYING");
        JsonNode logsAfterBad = ok(HttpMethod.GET, "/api/payments/" + paymentNo + "/callbacks", cashier, null);
        assertThat(logsAfterBad.get(0).path("processStatus").asText()).isEqualTo("REJECTED_SIGNATURE");
        assertThat(logsAfterBad.get(0).path("signatureValid").asInt()).isZero();

        String oldTimestamp = String.valueOf(System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(30));
        assertThat(callback(raw, signatureService.sign(oldTimestamp, raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                oldTimestamp).status()).isEqualTo(401);

        Map<String, Object> wrongAmount = callbackPayload("evt-wrong-amount", paymentNo, requestNo, "SUCCESS",
                new BigDecimal("1599.00"), 1);
        ApiResult ignored = sendSignedCallback(wrongAmount);
        assertThat(ignored.status()).isEqualTo(200);
        assertThat(ignored.data().path("status").asText()).isEqualTo("IGNORED");
        JsonNode unchanged = detail(cashier, requestId);
        assertThat(unchanged.path("status").asText()).isEqualTo("PAYING");
        assertThat(unchanged.path("payment").path("status").asText()).isEqualTo("PROCESSING");

        Map<String, Object> correct = callbackPayload("evt-security-success", paymentNo, requestNo, "SUCCESS",
                new BigDecimal("1500.00"), 1);
        assertThat(sendSignedCallback(correct).data().path("status").asText()).isEqualTo("PROCESSED");
        assertThat(detail(cashier, requestId).path("status").asText()).isEqualTo("PAID");
    }

    @Test
    void reconciliationRecoversFromGatewayTransportFailureAndLostCallback() throws Exception {
        when(gatewayClient.submit(any(PaymentInstruction.class)))
                .thenThrow(new PaymentGatewayException("支付网关连接失败或响应超时"));
        String applicant = login("zhangsan");
        String manager = login("lisi");
        String cashier = login("cashier");
        JsonNode draft = createDraft(applicant, "对账补偿机制验证采购", 900.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        String requestNo = submitted.path("requestNo").asText();
        ok(HttpMethod.POST, "/api/approvals/tasks/" + findTaskId(submitted, "部门负责人审批") + "/decision", manager,
                decision("APPROVE", submitted.path("version").asInt(), "同意"));
        JsonNode initiated = ok(HttpMethod.POST, "/api/payments/requests/" + requestId, cashier, null);
        String paymentNo = initiated.path("paymentNo").asText();
        assertThat(initiated.path("status").asText()).isEqualTo("PROCESSING");
        assertThat(initiated.path("lastError").asText()).contains("指令下发异常");
        assertThat(detail(cashier, requestId).path("status").asText()).isEqualTo("PAYING");

        when(gatewayClient.query(anyString())).thenReturn(new GatewayQueryResponse(paymentNo, "PROCESSING", 1, null, null, null, null));
        JsonNode stillProcessing = ok(HttpMethod.POST, "/api/payments/" + paymentNo + "/sync", cashier, null);
        assertThat(stillProcessing.path("status").asText()).isEqualTo("PROCESSING");
        assertThat(stillProcessing.path("lastError").isNull()).isTrue();
        assertThat(detail(cashier, requestId).path("timeline").toString()).contains("PAYMENT_SYNC");

        // Simulate a lost callback: gateway knows SUCCESS, but core has to discover it by active reconciliation.
        when(gatewayClient.query(anyString())).thenReturn(new GatewayQueryResponse(paymentNo, "SUCCESS", 1,
                "evt-reconcile-lost-callback", null, null, "2026-12-31T09:05:00Z"));
        jdbcTemplate.update("UPDATE payment_order SET updated_at = DATEADD('SECOND', -120, CURRENT_TIMESTAMP), last_checked_at = NULL WHERE payment_no = ?", paymentNo);
        int applied = reconcileService.reconcileDue();
        assertThat(applied).isEqualTo(1);
        JsonNode reconciled = detail(cashier, requestId);
        assertThat(reconciled.path("status").asText()).isEqualTo("PAID");
        assertThat(reconciled.path("payment").path("status").asText()).isEqualTo("SUCCESS");
        assertThat(reconciled.path("timeline").toString()).contains("PAYMENT_SUCCESS", "系统对账任务");

        // Re-delivery of the same event after reconciliation is a no-op duplicate.
        Map<String, Object> lateCallback = callbackPayload("evt-reconcile-lost-callback", paymentNo, requestNo,
                "SUCCESS", new BigDecimal("900.00"), 1);
        assertThat(sendSignedCallback(lateCallback).data().path("status").asText()).isEqualTo("DUPLICATE");
        assertThat(detail(cashier, requestId).path("status").asText()).isEqualTo("PAID");
    }

    @Test
    void concurrentApprovalsOnlyOneWins() throws Exception {
        String applicant = login("zhangsan");
        String manager = login("lisi");
        JsonNode draft = createDraft(applicant, "并发审批乐观锁测试采购", 6200.00);
        long requestId = draft.path("id").asLong();
        JsonNode submitted = submit(applicant, requestId, draft.path("version").asInt());
        long taskId = findTaskId(submitted, "部门负责人审批");
        int version = submitted.path("version").asInt();
        assertThat(manager).isNotBlank();
        AuthUser managerUser = (AuthUser) userDetailsService.loadUserByUsername("lisi");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            final int copy = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    approvalService.decide(taskId, new ApprovalDecisionRequest("APPROVE", version, "并发审批-" + copy), managerUser);
                    return "SUCCESS";
                } catch (BusinessException e) {
                    return "BUSINESS:" + e.getStatus().value();
                } catch (Exception e) {
                    return "ERROR:" + e.getClass().getSimpleName() + ":" + e.getMessage();
                }
            }));
        }
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        List<String> results = new ArrayList<>();
        for (Future<String> future : futures) {
            results.add(future.get(20, TimeUnit.SECONDS));
        }
        pool.shutdownNow();
        assertThat(results).filteredOn("SUCCESS"::equals).hasSize(1);
        assertThat(results).filteredOn(s -> !"SUCCESS".equals(s)).hasSize(1);
        assertThat(results).filteredOn(s -> !"SUCCESS".equals(s)).allMatch(s -> s.startsWith("BUSINESS:409"));

        JsonNode after = detail(manager, requestId);
        assertThat(after.path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(after.path("currentNodeName").asText()).isEqualTo("财务复核");
        assertThat(after.path("version").asInt()).isEqualTo(version + 1);
        assertThat(after.path("approvalRecords")).hasSize(1);
    }
}
