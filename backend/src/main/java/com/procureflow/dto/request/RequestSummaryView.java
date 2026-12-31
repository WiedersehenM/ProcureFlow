package com.procureflow.dto.request;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RequestSummaryView {
    private Long id;
    private String requestNo;
    private String title;
    private String status;
    private Long departmentId;
    private String departmentName;
    private Long applicantId;
    private String applicantName;
    private BigDecimal totalAmount;
    private String currency;
    private String currentNodeName;
    private Integer submissionRound;
    private Integer version;
    private String paymentStatus;
    private String paymentNo;
    private Integer paymentAttemptNo;
    private LocalDateTime submittedAt;
    private LocalDateTime approvedAt;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
