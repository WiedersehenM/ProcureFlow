package com.procureflow.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ApprovalRule {
    private Long id;
    private String name;
    private Long departmentId;
    private BigDecimal minAmount;
    private BigDecimal maxAmount;
    private Integer enabled;
    private Integer version;
    private Long createdBy;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
