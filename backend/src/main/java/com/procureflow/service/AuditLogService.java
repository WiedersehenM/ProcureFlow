package com.procureflow.service;

import com.procureflow.common.PageResult;
import com.procureflow.entity.AuditLog;
import com.procureflow.mapper.AuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogMapper auditLogMapper;

    public PageResult<AuditLog> search(String action, Long requestId, String keyword, LocalDate dateFrom,
                                      LocalDate dateTo, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String normalizedAction = StringUtils.hasText(action) ? action.trim().toUpperCase() : null;
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim() : null;
        LocalDateTime from = dateFrom == null ? null : dateFrom.atStartOfDay();
        LocalDateTime to = dateTo == null ? null : dateTo.plusDays(1).atStartOfDay();
        List<AuditLog> items = auditLogMapper.search(normalizedAction, requestId, normalizedKeyword, from, to,
                (safePage - 1) * safeSize, safeSize);
        long total = auditLogMapper.countSearch(normalizedAction, requestId, normalizedKeyword, from, to);
        return PageResult.of(items, total, safePage, safeSize);
    }
}
