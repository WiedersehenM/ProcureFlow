package com.procureflow.dto.rule;

import java.util.List;

public record RuleSnapshot(Long ruleId, String ruleName, Integer ruleVersion, List<NodeSnapshot> nodes) {

    public record NodeSnapshot(Integer nodeOrder, String nodeName, String approverRole) {
    }
}
