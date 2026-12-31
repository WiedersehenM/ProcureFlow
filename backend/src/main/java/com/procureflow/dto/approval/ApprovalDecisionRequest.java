package com.procureflow.dto.approval;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApprovalDecisionRequest(
        @NotBlank(message = "审批动作不能为空") String action,
        @NotNull(message = "缺少版本号") Integer version,
        @Size(max = 1000, message = "审批意见不能超过 1000 个字符") String comment) {
}
