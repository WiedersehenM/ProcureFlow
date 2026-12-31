package com.procureflow.dto.rule;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RuleView(
        Long id,
        String name,
        Long departmentId,
        String departmentName,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        boolean enabled,
        Integer version,
        List<RuleNodeView> nodes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
