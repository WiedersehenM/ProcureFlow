package com.procureflow.service;

import com.procureflow.common.BusinessException;
import com.procureflow.config.PaymentProperties;
import com.procureflow.domain.AuditActions;
import com.procureflow.domain.PaymentStatus;
import com.procureflow.domain.Roles;
import com.procureflow.dto.payment.PaymentApplyOutcome;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.entity.PurchaseRequest;
import com.procureflow.gateway.GatewayQueryResponse;
import com.procureflow.gateway.GatewaySubmitResponse;
import com.procureflow.gateway.PaymentGatewayClient;
import com.procureflow.gateway.PaymentGatewayException;
import com.procureflow.gateway.PaymentInstruction;
import com.procureflow.mapper.PaymentOrderMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileService {

    private final PaymentProperties properties;
    private final PaymentOrderMapper paymentOrderMapper;
    private final PurchaseRequestMapper requestMapper;
    private final PaymentGatewayClient gatewayClient;
    private final PaymentResultService resultService;
    private final AuditService auditService;

    /**
     * Scans stale PROCESSING payment orders, queries the gateway, and applies any terminal result
     * through the same idempotent result pipeline used by callbacks.
     */
    public int reconcileDue() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(properties.getReconcile().getStaleAfterSeconds());
        List<PaymentOrder> stale = paymentOrderMapper.findStaleProcessing(cutoff, properties.getReconcile().getBatchSize());
        int processed = 0;
        for (PaymentOrder payment : stale) {
            try {
                SyncOutcome outcome = syncInternal(payment, null);
                if (outcome.applied()) {
                    processed++;
                }
            } catch (Exception e) {
                log.warn("Reconciliation failed for paymentNo={}: {}", payment.getPaymentNo(), e.getMessage());
            }
        }
        return processed;
    }

    public PaymentOrder manualSync(String paymentNo, AuthUser actor) {
        if (!actor.hasPermission(Roles.PERM_PAYMENT_EXECUTE)) {
            throw BusinessException.forbidden("只有出纳角色可以触发主动对账");
        }
        PaymentOrder payment = paymentOrderMapper.findByPaymentNo(paymentNo);
        if (payment == null) {
            throw BusinessException.notFound("付款单不存在");
        }
        if (!PaymentStatus.PROCESSING.equals(payment.getStatus())) {
            throw BusinessException.conflict("仅付款中的记录可以同步状态，当前付款状态：" + payment.getStatus());
        }
        try {
            syncInternal(payment, actor);
        } catch (PaymentGatewayException e) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "主动同步失败：" + e.getMessage() + "，付款状态保持不变，请稍后重试");
        }
        return paymentOrderMapper.findById(payment.getId());
    }

    private SyncOutcome syncInternal(PaymentOrder payment, AuthUser actor) {
        GatewayQueryResponse response;
        try {
            response = gatewayClient.query(payment.getPaymentNo());
        } catch (PaymentGatewayException e) {
            LocalDateTime now = LocalDateTime.now();
            paymentOrderMapper.markChecked(payment.getId(), truncate("对账查询失败：" + e.getMessage(), 500), now);
            if (actor != null) {
                throw e;
            }
            log.warn("Gateway query failed during scheduled reconciliation: paymentNo={}, message={}",
                    payment.getPaymentNo(), e.getMessage());
            return new SyncOutcome(new PaymentApplyOutcome("IGNORED", "网关查询失败"), false, false);
        }
        String status = response == null || response.status() == null ? "" : response.status().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        if (PaymentStatus.SUCCESS.equals(status) || PaymentStatus.FAILED.equals(status)) {
            GatewayQueryResponse normalized = new GatewayQueryResponse(payment.getPaymentNo(), status,
                    response.attemptNo() == null ? payment.getAttemptNo() : response.attemptNo(),
                    response.eventId(), response.failureCode(), response.failureReason(), response.occurredAt());
            PaymentApplyOutcome outcome = resultService.applyReconciliation(normalized,
                    actor == null ? "系统对账任务" : actor.getDisplayName());
            return new SyncOutcome(outcome, "PROCESSED".equals(outcome.status()), false);
        }
        if ("PROCESSING".equals(status)) {
            paymentOrderMapper.markChecked(payment.getId(), null, now);
            if (actor != null) {
                auditService.record(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(), AuditActions.PAYMENT_SYNC,
                        actor, "主动查询支付网关：付款单 " + payment.getPaymentNo() + " 仍在处理中，等待异步回调或下次对账");
            }
            return new SyncOutcome(new PaymentApplyOutcome("PROCESSING", "网关仍在处理中"), false, false);
        }
        if ("NOT_FOUND".equals(status)) {
            PurchaseRequest request = requestMapper.findById(payment.getRequestId());
            if (request == null) {
                throw new IllegalStateException("付款单对应的采购申请不存在");
            }
            try {
                GatewaySubmitResponse resend = gatewayClient.submit(new PaymentInstruction(payment.getPaymentNo(),
                        request.getRequestNo(), payment.getAmount(), payment.getPayeeName(), payment.getPayeeBank(),
                        payment.getPayeeAccount(), payment.getAttemptNo()));
                if (resend == null || "REJECTED".equalsIgnoreCase(resend.status())) {
                    throw new PaymentGatewayException(resend == null ? "网关返回空响应" : resend.message());
                }
                paymentOrderMapper.markChecked(payment.getId(), null, now);
                String detail = "支付网关未找到付款单 " + payment.getPaymentNo() + "（此前指令可能未送达），已使用相同付款单号、相同尝试次数 "
                        + payment.getAttemptNo() + " 幂等补发付款指令";
                if (actor != null) {
                    auditService.record(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                            AuditActions.PAYMENT_SYNC, actor, detail);
                } else {
                    auditService.recordSystem(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                            AuditActions.PAYMENT_SYNC, "系统对账任务", detail);
                }
                return new SyncOutcome(new PaymentApplyOutcome("RESENT", "已幂等补发指令"), false, true);
            } catch (PaymentGatewayException e) {
                paymentOrderMapper.markChecked(payment.getId(), truncate("补发付款指令失败：" + e.getMessage(), 500), now);
                if (actor != null) {
                    throw e;
                }
                log.warn("Resend failed during reconciliation: paymentNo={}, message={}", payment.getPaymentNo(), e.getMessage());
                return new SyncOutcome(new PaymentApplyOutcome("IGNORED", "补发指令失败"), false, false);
            }
        }
        paymentOrderMapper.markChecked(payment.getId(), "支付网关返回未知状态：" + status, now);
        if (actor != null) {
            auditService.record(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(), AuditActions.PAYMENT_SYNC,
                    actor, "主动查询支付网关返回未知状态：" + status + "，付款状态保持不变");
        }
        return new SyncOutcome(new PaymentApplyOutcome("IGNORED", "网关返回未知状态"), false, false);
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record SyncOutcome(PaymentApplyOutcome outcome, boolean applied, boolean resent) {
    }
}
