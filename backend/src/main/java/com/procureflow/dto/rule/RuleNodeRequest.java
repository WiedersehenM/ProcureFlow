package com.procureflow.dto.rule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RuleNodeRequest(
        @NotBlank(message = "审批节点名称不能为空") @Size(max = 64, message = "审批节点名称不能超过 64 个字符") String nodeName,
        @NotBlank(message = "审批角色不能为空") String approverRole) {
}
