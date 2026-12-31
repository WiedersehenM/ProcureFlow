package com.procureflow.service;

import com.procureflow.common.TraceContext;
import com.procureflow.entity.AuditLog;
import com.procureflow.mapper.AuditLogMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.StringJoiner;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogMapper auditLogMapper;

    public void record(Long requestId, String entityType, Long entityId, String action, AuthUser actor, String detail) {
        AuditLog log = new AuditLog();
        log.setRequestId(requestId);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        log.setActorId(actor.getId());
        log.setActorName(actor.getDisplayName());
        log.setActorRole(String.join(",", actor.getRoles()));
        log.setDetail(detail);
        log.setTraceId(TraceContext.traceId());
        log.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(log);
    }

    public void recordSystem(Long requestId, String entityType, Long entityId, String action, String actorName, String detail) {
        AuditLog log = new AuditLog();
        log.setRequestId(requestId);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        log.setActorId(null);
        log.setActorName(actorName);
        log.setActorRole("SYSTEM");
        log.setDetail(detail);
        log.setTraceId(TraceContext.traceId());
        log.setCreatedAt(LocalDateTime.now());
        auditLogMapper.insert(log);
    }
}
