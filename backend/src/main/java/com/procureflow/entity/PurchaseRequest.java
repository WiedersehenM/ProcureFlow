package com.procureflow.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PurchaseRequest {
    private Long id;
    private String requestNo;
    private String title;
    private String purpose;
    private Long departmentId;
    private Long applicantId;
    private BigDecimal totalAmount;
    private String currency;
    private String status;
    private Integer currentNodeOrder;
    private Long ruleId;
    private Integer ruleVersion;
    private String ruleSnapshot;
    private Integer submissionRound;
    private Integer version;
    private String payeeName;
    private String payeeBank;
    private String payeeAccount;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
