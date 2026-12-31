package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApprovalRecord {
    private Long id;
    private Long requestId;
    private Long taskId;
    private Integer roundNo;
    private Integer nodeOrder;
    private String nodeName;
    private Long actorId;
    private String actorName;
    private String actorRole;
    private String action;
    private String comment;
    private LocalDateTime createdAt;
}
