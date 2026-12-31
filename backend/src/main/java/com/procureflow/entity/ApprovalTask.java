package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApprovalTask {
    private Long id;
    private Long requestId;
    private Integer roundNo;
    private Integer nodeOrder;
    private String nodeName;
    private String requiredRole;
    private Long assigneeId;
    private String status;
    private String comment;
    private Long actedBy;
    private LocalDateTime actedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
