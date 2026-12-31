package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AuditLog {
    private Long id;
    private Long requestId;
    private String entityType;
    private Long entityId;
    private String action;
    private Long actorId;
    private String actorName;
    private String actorRole;
    private String detail;
    private String traceId;
    private LocalDateTime createdAt;
}
