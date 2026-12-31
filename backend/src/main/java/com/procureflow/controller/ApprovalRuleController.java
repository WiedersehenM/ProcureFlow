package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.dto.rule.RuleSaveRequest;
import com.procureflow.dto.rule.RuleStatusRequest;
import com.procureflow.dto.rule.RuleView;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.ApprovalRuleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/approval-rules")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('RULE_MANAGE')")
public class ApprovalRuleController {

    private final ApprovalRuleService ruleService;

    @GetMapping
    public ApiResponse<List<RuleView>> list() {
        return ApiResponse.ok(ruleService.list());
    }

    @GetMapping("/{id}")
    public ApiResponse<RuleView> get(@PathVariable Long id) {
        return ApiResponse.ok(ruleService.get(id));
    }

    @PostMapping
    public ApiResponse<RuleView> create(@Valid @RequestBody RuleSaveRequest request) {
        return ApiResponse.ok(ruleService.create(request, SecurityUtils.currentUser()));
    }

    @PutMapping("/{id}")
    public ApiResponse<RuleView> update(@PathVariable Long id, @Valid @RequestBody RuleSaveRequest request) {
        return ApiResponse.ok(ruleService.update(id, request, SecurityUtils.currentUser()));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<RuleView> updateStatus(@PathVariable Long id, @Valid @RequestBody RuleStatusRequest request) {
        return ApiResponse.ok(ruleService.updateStatus(id, request, SecurityUtils.currentUser()));
    }
}
