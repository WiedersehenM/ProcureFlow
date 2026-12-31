package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.common.PageResult;
import com.procureflow.dto.request.RequestDetailView;
import com.procureflow.dto.request.RequestSaveRequest;
import com.procureflow.dto.request.RequestSummaryView;
import com.procureflow.dto.request.VersionRequest;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.RequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestService requestService;

    @GetMapping("/mine")
    public ApiResponse<PageResult<RequestSummaryView>> mine(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(requestService.listMine(SecurityUtils.currentUser(), status, keyword, dateFrom, dateTo, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<RequestDetailView> detail(@PathVariable Long id) {
        return ApiResponse.ok(requestService.getDetail(id, SecurityUtils.currentUser()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('REQUEST_CREATE')")
    public ApiResponse<RequestDetailView> create(@Valid @RequestBody RequestSaveRequest request) {
        return ApiResponse.ok("草稿已保存", requestService.create(request, SecurityUtils.currentUser()));
    }

    @PutMapping("/{id}")
    public ApiResponse<RequestDetailView> update(@PathVariable Long id, @Valid @RequestBody RequestSaveRequest request) {
        return ApiResponse.ok("采购申请已更新", requestService.update(id, request, SecurityUtils.currentUser()));
    }

    @PostMapping("/{id}/submit")
    public ApiResponse<RequestDetailView> submit(@PathVariable Long id, @Valid @RequestBody VersionRequest request) {
        return ApiResponse.ok("采购申请已提交审批", requestService.submit(id, request, SecurityUtils.currentUser()));
    }

    @PostMapping("/{id}/withdraw")
    public ApiResponse<RequestDetailView> withdraw(@PathVariable Long id, @Valid @RequestBody VersionRequest request) {
        return ApiResponse.ok("采购申请已撤回", requestService.withdraw(id, request, SecurityUtils.currentUser()));
    }
}
