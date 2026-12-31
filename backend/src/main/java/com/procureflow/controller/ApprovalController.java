package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.common.PageResult;
import com.procureflow.dto.approval.ApprovalDecisionRequest;
import com.procureflow.dto.approval.ApprovalTaskView;
import com.procureflow.dto.request.RequestDetailView;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('REQUEST_APPROVE')")
public class ApprovalController {

    private final ApprovalService approvalService;

    @GetMapping("/todo")
    public ApiResponse<PageResult<ApprovalTaskView>> todo(@RequestParam(required = false) String keyword,
                                                         @RequestParam(defaultValue = "1") int page,
                                                         @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(approvalService.todo(SecurityUtils.currentUser(), keyword, page, size));
    }

    @GetMapping("/history")
    public ApiResponse<PageResult<ApprovalTaskView>> history(@RequestParam(required = false) String keyword,
                                                            @RequestParam(defaultValue = "1") int page,
                                                            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(approvalService.history(SecurityUtils.currentUser(), keyword, page, size));
    }

    @PostMapping("/tasks/{taskId}/decision")
    public ApiResponse<RequestDetailView> decide(@PathVariable Long taskId,
                                                 @Valid @RequestBody ApprovalDecisionRequest request) {
        return ApiResponse.ok("审批操作已完成", approvalService.decide(taskId, request, SecurityUtils.currentUser()));
    }
}
