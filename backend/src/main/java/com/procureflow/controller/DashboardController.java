package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.dto.dashboard.DashboardSummary;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/summary")
    public ApiResponse<DashboardSummary> summary() {
        return ApiResponse.ok(dashboardService.summary(SecurityUtils.currentUser()));
    }
}
