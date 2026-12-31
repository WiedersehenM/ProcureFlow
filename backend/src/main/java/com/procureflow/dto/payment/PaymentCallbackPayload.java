package com.procureflow.dto.payment;

import java.math.BigDecimal;

public record PaymentCallbackPayload(
        String eventId,
        String eventType,
        String paymentNo,
        String requestNo,
        String status,
        BigDecimal amount,
        Integer attemptNo,
        String failureCode,
        String failureReason,
        String occurredAt) {
}
