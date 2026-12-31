package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PaymentCallbackLog {
    private Long id;
    private String eventId;
    private String paymentNo;
    private String rawPayload;
    private Integer signatureValid;
    private String processStatus;
    private String resultMessage;
    private String origin;
    private String traceId;
    private LocalDateTime receivedAt;
    private LocalDateTime processedAt;
}
