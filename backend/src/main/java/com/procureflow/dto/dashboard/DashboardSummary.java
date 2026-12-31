package com.procureflow.dto.dashboard;

import com.procureflow.dto.request.RequestSummaryView;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record DashboardSummary(
        Map<String, Long> myStatusCounts,
        long myTotalCount,
        BigDecimal myActiveAmount,
        long todoCount,
        long processedCount,
        long paymentActionCount,
        List<RequestSummaryView> recentRequests) {
}
