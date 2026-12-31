package com.procureflow.dto.approval;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ApprovalTaskView {
    private Long id;
    private Long requestId;
    private String requestNo;
    private String title;
    private String departmentName;
    private String applicantName;
    private BigDecimal totalAmount;
    private String currency;
    private String nodeName;
    private Integer nodeOrder;
    private Integer roundNo;
    private String requiredRole;
    private String taskStatus;
    private String comment;
    private LocalDateTime actedAt;
    private LocalDateTime submittedAt;
}
