package com.procureflow.entity;

import lombok.Data;

@Data
public class ApprovalRuleNode {
    private Long id;
    private Long ruleId;
    private Integer nodeOrder;
    private String nodeName;
    private String approverRole;
}
