package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PaymentProcessedEvent {
    private String eventId;
    private String paymentNo;
    private String status;
    private LocalDateTime processedAt;
}
