package com.procureflow.service;

import com.procureflow.domain.AuditActions;
import com.procureflow.domain.PaymentStatus;
import com.procureflow.domain.RequestStatus;
import com.procureflow.dto.payment.PaymentApplyOutcome;
import com.procureflow.dto.payment.PaymentCallbackPayload;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.entity.PaymentProcessedEvent;
import com.procureflow.entity.PurchaseRequest;
import com.procureflow.gateway.GatewayQueryResponse;
import com.procureflow.mapper.PaymentOrderMapper;
import com.procureflow.mapper.PaymentProcessedEventMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentResultService {

    private final PaymentOrderMapper paymentOrderMapper;
    private final PaymentProcessedEventMapper processedEventMapper;
    private final PurchaseRequestMapper requestMapper;
    private final AuditService auditService;

    @Transactional
    public PaymentApplyOutcome applyCallback(PaymentCallbackPayload payload) {
        if (payload == null || !StringUtils.hasText(payload.eventId())) {
            return new PaymentApplyOutcome("IGNORED", "回调缺少 eventId，无法进行幂等处理");
        }
        if (payload.eventType() != null && !"PAYMENT_RESULT".equals(payload.eventType())) {
            return new PaymentApplyOutcome("IGNORED", "不支持的回调事件类型：" + payload.eventType());
        }
        return applyInternal(payload.eventId().trim(), payload.paymentNo(), payload.status(), payload.attemptNo(),
                payload.amount(), payload.failureCode(), payload.failureReason(), "模拟支付网关");
    }

    @Transactional
    public PaymentApplyOutcome applyReconciliation(GatewayQueryResponse response, String actorName) {
        if (response == null || !StringUtils.hasText(response.paymentNo())) {
            return new PaymentApplyOutcome("IGNORED", "对账查询响应无效");
        }
        String eventId = StringUtils.hasText(response.eventId())
                ? response.eventId()
                : "reconcile:" + response.paymentNo() + ":" + response.attemptNo() + ":" + response.status();
        return applyInternal(eventId, response.paymentNo(), response.status(), response.attemptNo(), null,
                response.failureCode(), response.failureReason(), actorName == null ? "系统对账任务" : actorName);
    }

    private PaymentApplyOutcome applyInternal(String eventId, String paymentNo, String rawStatus, Integer attemptNo,
                                              BigDecimal callbackAmount, String failureCode, String failureReason,
                                              String actorName) {
        if (!StringUtils.hasText(paymentNo) || !StringUtils.hasText(rawStatus)) {
            return new PaymentApplyOutcome("IGNORED", "回调缺少 paymentNo 或 status");
        }
        String status = rawStatus.trim().toUpperCase(Locale.ROOT);
        if (!PaymentStatus.SUCCESS.equals(status) && !PaymentStatus.FAILED.equals(status)) {
            return new PaymentApplyOutcome("IGNORED", "不支持的付款结果状态：" + rawStatus);
        }
        if (attemptNo == null || attemptNo < 1) {
            return new PaymentApplyOutcome("IGNORED", "回调缺少有效的尝试次数 attemptNo");
        }
        String normalizedPaymentNo = paymentNo.trim();
        LocalDateTime now = LocalDateTime.now();
        PaymentProcessedEvent event = new PaymentProcessedEvent();
        event.setEventId(eventId);
        event.setPaymentNo(normalizedPaymentNo);
        event.setStatus(status);
        event.setProcessedAt(now);
        int inserted = processedEventMapper.insertIgnore(event);
        if (inserted == 0) {
            return new PaymentApplyOutcome("DUPLICATE", "重复事件 " + eventId + "，幂等忽略，不重复变更状态");
        }
        PaymentOrder payment = paymentOrderMapper.findByPaymentNo(normalizedPaymentNo);
        if (payment == null) {
            return new PaymentApplyOutcome("IGNORED", "付款单不存在：" + normalizedPaymentNo);
        }
        if (callbackAmount != null && payment.getAmount().compareTo(callbackAmount) != 0) {
            log.warn("Payment result amount mismatch: paymentNo={}, expected={}, callback={}",
                    normalizedPaymentNo, payment.getAmount(), callbackAmount);
            auditService.recordSystem(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                    AuditActions.PAYMENT_GATEWAY_ERROR, "支付回调处理器",
                    "回调事件 " + eventId + " 的金额与付款单不一致，已忽略且未变更任何状态，请人工核查");
            return new PaymentApplyOutcome("IGNORED", "回调金额与付款单金额不一致，已忽略");
        }
        if (!PaymentStatus.PROCESSING.equals(payment.getStatus())) {
            return new PaymentApplyOutcome("IGNORED", "付款单当前状态为 " + payment.getStatus()
                    + "，过期或乱序结果不回退状态");
        }
        if (!payment.getAttemptNo().equals(attemptNo)) {
            return new PaymentApplyOutcome("IGNORED", "回调尝试次数 " + attemptNo + " 与付款单当前尝试次数 "
                    + payment.getAttemptNo() + " 不一致，过期结果已忽略");
        }
        int paymentUpdated;
        String requestTargetStatus;
        LocalDateTime paidAt;
        if (PaymentStatus.SUCCESS.equals(status)) {
            paymentUpdated = paymentOrderMapper.markSuccess(payment.getId(), attemptNo, now);
            requestTargetStatus = RequestStatus.PAID.name();
            paidAt = now;
        } else {
            String code = StringUtils.hasText(failureCode) ? truncate(failureCode.trim(), 64) : "PAYMENT_FAILED";
            String reason = StringUtils.hasText(failureReason) ? truncate(failureReason.trim(), 255) : "支付网关返回付款失败";
            paymentUpdated = paymentOrderMapper.markFailed(payment.getId(), attemptNo, code, reason, now);
            requestTargetStatus = RequestStatus.PAYMENT_FAILED.name();
            paidAt = null;
        }
        if (paymentUpdated != 1) {
            return new PaymentApplyOutcome("IGNORED", "付款单状态已发生变化，结果未应用");
        }
        PurchaseRequest request = requestMapper.findById(payment.getRequestId());
        if (request == null) {
            throw new IllegalStateException("付款单对应的采购申请不存在：" + payment.getRequestId());
        }
        int requestUpdated = requestMapper.updatePaymentStatus(request.getId(), RequestStatus.PAYING.name(),
                requestTargetStatus, request.getVersion(), now, paidAt);
        if (requestUpdated != 1) {
            throw new IllegalStateException("采购申请状态与付款单不一致，无法应用付款结果：requestId=" + request.getId());
        }
        String amount = payment.getAmount().toPlainString();
        if (PaymentStatus.SUCCESS.equals(status)) {
            auditService.recordSystem(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                    AuditActions.PAYMENT_SUCCESS, actorName,
                    "付款成功：付款单号 " + payment.getPaymentNo() + "，金额 ¥" + amount + "，第 " + attemptNo
                            + " 次尝试，回调事件 " + eventId);
            return new PaymentApplyOutcome("PROCESSED", "付款成功结果已入账");
        }
        int remaining = Math.max(0, payment.getMaxAttempts() - attemptNo);
        String reasonForAudit = StringUtils.hasText(failureReason) ? failureReason.trim() : "支付网关返回付款失败";
        auditService.recordSystem(payment.getRequestId(), "PAYMENT_ORDER", payment.getId(),
                AuditActions.PAYMENT_FAILED, actorName,
                "付款失败：付款单号 " + payment.getPaymentNo() + "，金额 ¥" + amount + "，第 " + attemptNo
                        + " 次尝试，原因：" + reasonForAudit
                        + (remaining > 0 ? "；剩余可重试次数 " + remaining : "；已达最大尝试次数，需人工核查后处理")
                        + "，回调事件 " + eventId);
        return new PaymentApplyOutcome("PROCESSED", "付款失败结果已记录");
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
