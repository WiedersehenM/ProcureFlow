package com.procureflow.service;

import com.procureflow.common.BusinessException;
import com.procureflow.domain.AuditActions;
import com.procureflow.domain.Roles;
import com.procureflow.dto.rule.RuleNodeRequest;
import com.procureflow.dto.rule.RuleNodeView;
import com.procureflow.dto.rule.RuleSaveRequest;
import com.procureflow.dto.rule.RuleStatusRequest;
import com.procureflow.dto.rule.RuleView;
import com.procureflow.entity.ApprovalRule;
import com.procureflow.entity.ApprovalRuleNode;
import com.procureflow.entity.Department;
import com.procureflow.mapper.ApprovalRuleMapper;
import com.procureflow.mapper.ApprovalRuleNodeMapper;
import com.procureflow.mapper.DepartmentMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApprovalRuleService {

    private final ApprovalRuleMapper ruleMapper;
    private final ApprovalRuleNodeMapper nodeMapper;
    private final DepartmentMapper departmentMapper;
    private final AuditService auditService;

    public record MatchedRule(ApprovalRule rule, List<ApprovalRuleNode> nodes) {
    }

    public List<RuleView> list() {
        Map<Long, String> departmentNames = departmentMapper.findAll().stream()
                .collect(Collectors.toMap(Department::getId, Department::getName));
        return ruleMapper.findAll().stream().map(rule -> toView(rule, departmentNames.get(rule.getDepartmentId()))).toList();
    }

    public RuleView get(Long id) {
        ApprovalRule rule = requireRule(id);
        Department department = rule.getDepartmentId() == null ? null : departmentMapper.findById(rule.getDepartmentId());
        return toView(rule, department == null ? null : department.getName());
    }

    @Transactional
    public RuleView create(RuleSaveRequest request, AuthUser actor) {
        ApprovalRule rule = new ApprovalRule();
        boolean enabled = request.enabled() == null || request.enabled();
        applyRequest(rule, request, enabled);
        validateRule(rule, request.nodes(), null);
        LocalDateTime now = LocalDateTime.now();
        rule.setVersion(1);
        rule.setCreatedBy(actor.getId());
        rule.setUpdatedBy(actor.getId());
        rule.setCreatedAt(now);
        rule.setUpdatedAt(now);
        ruleMapper.insert(rule);
        insertNodes(rule.getId(), request.nodes());
        auditService.record(null, "APPROVAL_RULE", rule.getId(), AuditActions.RULE_CREATED, actor,
                "创建审批规则「" + rule.getName() + "」，版本 v" + rule.getVersion() + "，状态：" + (enabled ? "启用" : "停用"));
        return get(rule.getId());
    }

    @Transactional
    public RuleView update(Long id, RuleSaveRequest request, AuthUser actor) {
        ApprovalRule rule = requireRule(id);
        if (request.version() == null) {
            throw BusinessException.badRequest("缺少规则版本号");
        }
        if (!request.version().equals(rule.getVersion())) {
            throw BusinessException.conflict("规则已被其他人修改，请刷新后重试");
        }
        boolean enabled = request.enabled() == null ? rule.getEnabled() == 1 : request.enabled();
        applyRequest(rule, request, enabled);
        validateRule(rule, request.nodes(), id);
        rule.setUpdatedBy(actor.getId());
        rule.setUpdatedAt(LocalDateTime.now());
        int updated = ruleMapper.update(rule);
        if (updated != 1) {
            throw BusinessException.conflict("规则已被其他人修改，请刷新后重试");
        }
        nodeMapper.deleteByRuleId(id);
        insertNodes(id, request.nodes());
        RuleView view = get(id);
        auditService.record(null, "APPROVAL_RULE", id, AuditActions.RULE_UPDATED, actor,
                "更新审批规则「" + rule.getName() + "」至 v" + view.version() + "；在途申请仍使用各自提交时的规则快照");
        return view;
    }

    @Transactional
    public RuleView updateStatus(Long id, RuleStatusRequest request, AuthUser actor) {
        ApprovalRule rule = requireRule(id);
        if (!request.version().equals(rule.getVersion())) {
            throw BusinessException.conflict("规则已被其他人修改，请刷新后重试");
        }
        boolean enabling = request.enabled();
        if (enabling) {
            validateNoOverlap(rule, id);
        }
        LocalDateTime now = LocalDateTime.now();
        int updated = ruleMapper.updateStatus(id, enabling ? 1 : 0, request.version(), actor.getId(), now);
        if (updated != 1) {
            throw BusinessException.conflict("规则已被其他人修改，请刷新后重试");
        }
        auditService.record(null, "APPROVAL_RULE", id, AuditActions.RULE_STATUS_CHANGED, actor,
                (enabling ? "启用" : "停用") + "审批规则「" + rule.getName() + "」");
        return get(id);
    }

    /**
     * Finds the enabled rule that applies to the department and amount.
     * Amount ranges are half-open [minAmount, maxAmount). Department-specific rules take precedence,
     * then the highest version is selected.
     */
    public MatchedRule match(Long departmentId, BigDecimal amount) {
        for (ApprovalRule rule : ruleMapper.findEnabled()) {
            boolean departmentMatches = rule.getDepartmentId() == null || Objects.equals(rule.getDepartmentId(), departmentId);
            boolean lowerOk = amount.compareTo(rule.getMinAmount()) >= 0;
            boolean upperOk = rule.getMaxAmount() == null || amount.compareTo(rule.getMaxAmount()) < 0;
            if (departmentMatches && lowerOk && upperOk) {
                return new MatchedRule(rule, nodeMapper.findByRuleId(rule.getId()));
            }
        }
        throw new BusinessException(HttpStatus.UNPROCESSABLE_ENTITY,
                "当前部门和采购金额未匹配到已启用的审批规则，请联系管理员配置规则");
    }

    private void applyRequest(ApprovalRule rule, RuleSaveRequest request, boolean enabled) {
        rule.setName(request.name().trim());
        rule.setDepartmentId(request.departmentId());
        rule.setMinAmount(request.minAmount());
        rule.setMaxAmount(request.maxAmount());
        rule.setEnabled(enabled ? 1 : 0);
    }

    private void validateRule(ApprovalRule rule, List<RuleNodeRequest> nodes, Long excludeId) {
        if (rule.getMaxAmount() != null && rule.getMaxAmount().compareTo(rule.getMinAmount()) <= 0) {
            throw BusinessException.badRequest("金额上限必须大于金额下限");
        }
        if (rule.getDepartmentId() != null && departmentMapper.findById(rule.getDepartmentId()) == null) {
            throw BusinessException.badRequest("所选部门不存在");
        }
        Set<String> roles = new HashSet<>();
        for (RuleNodeRequest node : nodes) {
            if (!Roles.isApproverRole(node.approverRole())) {
                throw BusinessException.badRequest("不支持的审批角色：" + node.approverRole());
            }
            if (!roles.add(node.approverRole())) {
                throw BusinessException.badRequest("同一审批规则中，每个审批角色只能出现一次");
            }
        }
        if (rule.getEnabled() == 1) {
            validateNoOverlap(rule, excludeId);
        }
    }

    private void validateNoOverlap(ApprovalRule candidate, Long excludeId) {
        for (ApprovalRule existing : ruleMapper.findEnabled()) {
            if (excludeId != null && excludeId.equals(existing.getId())) {
                continue;
            }
            if (!Objects.equals(existing.getDepartmentId(), candidate.getDepartmentId())) {
                continue;
            }
            boolean newStartsBeforeExistingEnds = existing.getMaxAmount() == null
                    || candidate.getMinAmount().compareTo(existing.getMaxAmount()) < 0;
            boolean existingStartsBeforeNewEnds = candidate.getMaxAmount() == null
                    || existing.getMinAmount().compareTo(candidate.getMaxAmount()) < 0;
            if (newStartsBeforeExistingEnds && existingStartsBeforeNewEnds) {
                throw BusinessException.conflict("金额区间与已启用规则「" + existing.getName() + "」重叠，请调整区间或先停用冲突规则");
            }
        }
    }

    private void insertNodes(Long ruleId, List<RuleNodeRequest> nodes) {
        int order = 1;
        for (RuleNodeRequest request : nodes) {
            ApprovalRuleNode node = new ApprovalRuleNode();
            node.setRuleId(ruleId);
            node.setNodeOrder(order++);
            node.setNodeName(request.nodeName().trim());
            node.setApproverRole(request.approverRole());
            nodeMapper.insert(node);
        }
    }

    private ApprovalRule requireRule(Long id) {
        ApprovalRule rule = ruleMapper.findById(id);
        if (rule == null) {
            throw BusinessException.notFound("审批规则不存在");
        }
        return rule;
    }

    private RuleView toView(ApprovalRule rule, String departmentName) {
        List<RuleNodeView> nodes = nodeMapper.findByRuleId(rule.getId()).stream()
                .map(n -> new RuleNodeView(n.getId(), n.getNodeOrder(), n.getNodeName(), n.getApproverRole()))
                .toList();
        return new RuleView(rule.getId(), rule.getName(), rule.getDepartmentId(), departmentName,
                rule.getMinAmount(), rule.getMaxAmount(), rule.getEnabled() == 1, rule.getVersion(),
                nodes, rule.getCreatedAt(), rule.getUpdatedAt());
    }
}
