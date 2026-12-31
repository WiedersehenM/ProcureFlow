package com.procureflow.mapper;

import com.procureflow.entity.ApprovalRuleNode;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ApprovalRuleNodeMapper {

    @Select("SELECT * FROM approval_rule_node WHERE rule_id = #{ruleId} ORDER BY node_order")
    List<ApprovalRuleNode> findByRuleId(Long ruleId);

    @Insert("INSERT INTO approval_rule_node (rule_id, node_order, node_name, approver_role) " +
            "VALUES (#{ruleId}, #{nodeOrder}, #{nodeName}, #{approverRole})")
    int insert(ApprovalRuleNode node);

    @Delete("DELETE FROM approval_rule_node WHERE rule_id = #{ruleId}")
    int deleteByRuleId(Long ruleId);
}
