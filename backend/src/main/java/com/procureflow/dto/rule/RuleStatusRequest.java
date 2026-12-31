package com.procureflow.dto.rule;

import jakarta.validation.constraints.NotNull;

public record RuleStatusRequest(
        @NotNull(message = "请指定启用状态") Boolean enabled,
        @NotNull(message = "缺少规则版本号") Integer version) {
}
