package com.procureflow.dto.payment;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PaymentQueueView {
    private Long paymentId;
    private String paymentNo;
    private Long requestId;
    private String requestNo;
    private String title;
    private String departmentName;
    private String applicantName;
    private String purpose;
    private BigDecimal amount;
    private String requestStatus;
    private LocalDateTime approvedAt;
    private String payeeName;
    private String payeeBank;
    private String payeeAccount;
    private String paymentStatus;
    private Integer attemptNo;
    private Integer maxAttempts;
    private String failureCode;
    private String failureReason;
    private String lastError;
    private LocalDateTime lastCheckedAt;
    private LocalDateTime completedAt;
    private LocalDateTime paymentCreatedAt;
    private LocalDateTime paymentUpdatedAt;
}
