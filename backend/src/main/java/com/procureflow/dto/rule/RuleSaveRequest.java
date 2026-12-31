package com.procureflow.dto.rule;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record RuleSaveRequest(
        @NotBlank(message = "规则名称不能为空") @Size(max = 128, message = "规则名称不能超过 128 个字符") String name,
        Long departmentId,
        @NotNull(message = "金额下限不能为空")
        @DecimalMin(value = "0.00", message = "金额下限不能小于 0")
        @Digits(integer = 16, fraction = 2, message = "金额下限最多保留两位小数") BigDecimal minAmount,
        @DecimalMin(value = "0.01", message = "金额上限必须大于 0")
        @Digits(integer = 16, fraction = 2, message = "金额上限最多保留两位小数") BigDecimal maxAmount,
        @NotEmpty(message = "至少配置一个审批节点") @Size(max = 10, message = "审批节点不能超过 10 个") @Valid List<RuleNodeRequest> nodes,
        Boolean enabled,
        Integer version) {
}
