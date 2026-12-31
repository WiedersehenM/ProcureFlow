package com.procureflow.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PaymentOrder {
    private Long id;
    private String paymentNo;
    private Long requestId;
    private BigDecimal amount;
    private String payeeName;
    private String payeeBank;
    private String payeeAccount;
    private String status;
    private Integer attemptNo;
    private Integer maxAttempts;
    private String failureCode;
    private String failureReason;
    private String lastError;
    private LocalDateTime lastCheckedAt;
    private Long initiatedBy;
    private LocalDateTime completedAt;
    private Integer version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
