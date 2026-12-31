package com.procureflow.service;

import com.procureflow.common.BusinessException;
import com.procureflow.common.PageResult;
import com.procureflow.config.PaymentProperties;
import com.procureflow.domain.AuditActions;
import com.procureflow.domain.PaymentStatus;
import com.procureflow.domain.RequestStatus;
import com.procureflow.domain.Roles;
import com.procureflow.dto.payment.PaymentQueueView;
import com.procureflow.entity.PaymentCallbackLog;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.entity.PurchaseRequest;
import com.procureflow.gateway.GatewaySubmitResponse;
import com.procureflow.gateway.PaymentGatewayClient;
import com.procureflow.gateway.PaymentGatewayException;
import com.procureflow.gateway.PaymentInstruction;
import com.procureflow.mapper.PaymentCallbackLogMapper;
import com.procureflow.mapper.PaymentOrderMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import com.procureflow.security.AuthUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class PaymentService {

    private final PaymentOrderMapper paymentOrderMapper;
    private final PaymentCallbackLogMapper callbackLogMapper;
    private final PurchaseRequestMapper requestMapper;
    private final PaymentGatewayClient gatewayClient;
    private final PaymentProperties properties;
    private final AuditService auditService;
    private final TransactionTemplate txTemplate;

    public PaymentService(PaymentOrderMapper paymentOrderMapper, PaymentCallbackLogMapper callbackLogMapper,
                          PurchaseRequestMapper requestMapper, PaymentGatewayClient gatewayClient,
                          PaymentProperties properties, AuditService auditService,
                          PlatformTransactionManager transactionManager) {
        this.paymentOrderMapper = paymentOrderMapper;
        this.callbackLogMapper = callbackLogMapper;
        this.requestMapper = requestMapper;
        this.gatewayClient = gatewayClient;
        this.properties = properties;
        this.auditService = auditService;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    public PageResult<PaymentQueueView> queue(String status, String keyword, int page, int size) {
        String normalizedStatus = null;
        if (StringUtils.hasText(status)) {
            normalizedStatus = status.trim().toUpperCase();
            if (!RequestStatus.PAYMENT_STAGE.contains(normalizedStatus)) {
                throw BusinessException.badRequest("无效的付款状态筛选条件");
            }
        }
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<PaymentQueueView> items = paymentOrderMapper.findQueue(normalizedStatus, kw,
                (safePage - 1) * safeSize, safeSize);
        long total = paymentOrderMapper.countQueue(normalizedStatus, kw);
        return PageResult.of(items, total, safePage, safeSize);
    }

    public List<PaymentCallbackLog> callbacks(String paymentNo, AuthUser actor) {
        requirePaymentView(actor);
        requirePayment(paymentNo);
        return callbackLogMapper.findByPaymentNo(paymentNo, 20);
    }

    /**
     * Creates the payment order and moves the request to PAYING in one local transaction.
     * The remote gateway call happens strictly after commit; a transport failure leaves the order PROCESSING
     * so the reconciliation job can query the gateway later.
     */
    public PaymentOrder initiate(Long requestId, AuthUser actor) {
        requirePaymentExecute(actor);
        Initiated initiated = txTemplate.execute(status -> {
            PurchaseRequest request = requestMapper.findById(requestId);
            if (request == null) {
                throw BusinessException.notFound("采购申请不存在");
            }
            if (!RequestStatus.APPROVED.name().equals(request.getStatus())) {
                throw BusinessException.conflict("仅审批通过且待付款的申请可以发起付款，当前状态：" + request.getStatus());
            }
            if (paymentOrderMapper.findByRequestId(requestId) != null) {
                throw BusinessException.conflict("该申请已存在付款记录，如需继续请使用重试或同步功能");
            }
            if (!StringUtils.hasText(request.getPayeeName()) || !StringUtils.hasText(request.getPayeeBank())
                    || !StringUtils.hasText(request.getPayeeAccount())) {
                throw BusinessException.conflict("申请单收款信息不完整，无法发起付款");
            }
            LocalDateTime now = LocalDateTime.now();
            PaymentOrder payment = new PaymentOrder();
            payment.setPaymentNo("TMP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24));
            payment.setRequestId(requestId);
            payment.setAmount(request.getTotalAmount());
            payment.setPayeeName(request.getPayeeName());
            payment.setPayeeBank(request.getPayeeBank());
            payment.setPayeeAccount(request.getPayeeAccount());
            payment.setStatus(PaymentStatus.PROCESSING);
            payment.setAttemptNo(1);
            payment.setMaxAttempts(properties.getMaxAttempts());
            payment.setInitiatedBy(actor.getId());
            payment.setVersion(0);
            payment.setCreatedAt(now);
            payment.setUpdatedAt(now);
            paymentOrderMapper.insert(payment);
            String paymentNo = "PAY" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                    + String.format("%06d", payment.getId());
            paymentOrderMapper.updatePaymentNo(payment.getId(), paymentNo);
            payment.setPaymentNo(paymentNo);
            int updated = requestMapper.updatePaymentStatus(requestId, RequestStatus.APPROVED.name(),
                    RequestStatus.PAYING.name(), request.getVersion(), now, null);
            if (updated != 1) {
                throw BusinessException.conflict("申请单状态已发生变化，无法发起付款，请刷新后重试");
            }
            auditService.record(requestId, "PAYMENT_ORDER", payment.getId(), AuditActions.PAYMENT_INITIATED, actor,
                    "发起对公付款：付款单号 " + paymentNo + "，金额 ¥" + payment.getAmount().toPlainString()
                            + "，收款方 " + payment.getPayeeName() + "，第 1 次尝试，最大尝试次数 " + payment.getMaxAttempts());
            return new Initiated(payment, request.getRequestNo());
        });
        return dispatch(initiated);
    }

    public PaymentOrder retry(String paymentNo, AuthUser actor) {
        requirePaymentExecute(actor);
        Initiated initiated = txTemplate.execute(status -> {
            PaymentOrder payment = paymentOrderMapper.findByPaymentNo(paymentNo);
            if (payment == null) {
                throw BusinessException.notFound("付款单不存在");
            }
            PurchaseRequest request = requestMapper.findById(payment.getRequestId());
            if (request == null) {
                throw BusinessException.notFound("付款单对应的采购申请不存在");
            }
            if (!PaymentStatus.FAILED.equals(payment.getStatus())) {
                throw BusinessException.conflict("仅付款失败的记录可以重试，当前付款状态：" + payment.getStatus());
            }
            if (payment.getAttemptNo() >= payment.getMaxAttempts()) {
                throw BusinessException.conflict("已达到最大重试次数（" + payment.getMaxAttempts() + " 次），请核对收款信息后联系管理员");
            }
            if (!RequestStatus.PAYMENT_FAILED.name().equals(request.getStatus())) {
                throw BusinessException.conflict("采购申请状态与付款记录不一致，无法重试");
            }
            LocalDateTime now = LocalDateTime.now();
            int paymentUpdated = paymentOrderMapper.resetForRetry(payment.getId(), payment.getAttemptNo(), now);
            if (paymentUpdated != 1) {
                throw BusinessException.conflict("付款记录状态已发生变化，请刷新后重试");
            }
            int requestUpdated = requestMapper.updatePaymentStatus(request.getId(), RequestStatus.PAYMENT_FAILED.name(),
                    RequestStatus.PAYING.name(), request.getVersion(), now, null);
            if (requestUpdated != 1) {
                throw BusinessException.conflict("采购申请状态已发生变化，请刷新后重试");
            }
            PaymentOrder refreshed = paymentOrderMapper.findById(payment.getId());
            auditService.record(request.getId(), "PAYMENT_ORDER", payment.getId(), AuditActions.PAYMENT_RETRY, actor,
                    "重试付款：付款单号 " + payment.getPaymentNo() + "，金额 ¥" + payment.getAmount().toPlainString()
                            + "，第 " + refreshed.getAttemptNo() + " 次尝试（最大 " + refreshed.getMaxAttempts()
                            + " 次），上次失败原因：" + (payment.getFailureReason() == null ? "未知" : payment.getFailureReason()));
            return new Initiated(refreshed, request.getRequestNo());
        });
        return dispatch(initiated);
    }

    private PaymentOrder dispatch(Initiated initiated) {
        PaymentOrder payment = initiated.payment();
        try {
            GatewaySubmitResponse response = gatewayClient.submit(new PaymentInstruction(
                    payment.getPaymentNo(), initiated.requestNo(), payment.getAmount(), payment.getPayeeName(),
                    payment.getPayeeBank(), payment.getPayeeAccount(), payment.getAttemptNo()));
            if (response == null || "REJECTED".equalsIgnoreCase(response.status())) {
                throw new PaymentGatewayException(response == null || !StringUtils.hasText(response.message())
                        ? "支付网关拒绝接收付款指令" : response.message());
            }
            return paymentOrderMapper.findById(payment.getId());
        } catch (RuntimeException ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            log.warn("Dispatch payment failed, paymentNo={}, attempt={}: {}", payment.getPaymentNo(), payment.getAttemptNo(), message);
            txTemplate.executeWithoutResult(status -> {
                paymentOrderMapper.markChecked(payment.getId(), truncate("指令下发异常：" + message, 500), LocalDateTime.now());
                auditService.recordSystem(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                        AuditActions.PAYMENT_GATEWAY_ERROR, "支付指令调度器",
                        "付款指令下发异常：" + message + "；付款单保持处理中，将由主动对账查询网关状态");
            });
            return paymentOrderMapper.findById(payment.getId());
        }
    }

    private PaymentOrder requirePayment(String paymentNo) {
        PaymentOrder payment = paymentOrderMapper.findByPaymentNo(paymentNo);
        if (payment == null) {
            throw BusinessException.notFound("付款单不存在");
        }
        return payment;
    }

    private void requirePaymentExecute(AuthUser actor) {
        if (!actor.hasPermission(Roles.PERM_PAYMENT_EXECUTE)) {
            throw BusinessException.forbidden("只有出纳角色可以发起、重试或同步付款");
        }
    }

    private void requirePaymentView(AuthUser actor) {
        if (!actor.hasPermission(Roles.PERM_PAYMENT_VIEW)) {
            throw BusinessException.forbidden("当前账号无权查看付款信息");
        }
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private record Initiated(PaymentOrder payment, String requestNo) {
    }
}
