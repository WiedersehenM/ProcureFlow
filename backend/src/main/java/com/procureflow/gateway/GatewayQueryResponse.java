package com.procureflow.gateway;

public record GatewayQueryResponse(
        String paymentNo,
        String status,
        Integer attemptNo,
        String eventId,
        String failureCode,
        String failureReason,
        String occurredAt) {
}
