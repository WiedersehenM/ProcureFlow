package com.procureflow.service;

import com.procureflow.domain.RequestStatus;
import com.procureflow.domain.Roles;
import com.procureflow.dto.dashboard.DashboardSummary;
import com.procureflow.dto.dashboard.StatusAggregate;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.mapper.PaymentOrderMapper;
import com.procureflow.mapper.PurchaseRequestMapper;
import com.procureflow.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final Set<String> ACTIVE_STATUSES = Set.of("DRAFT", RequestStatus.PENDING_APPROVAL.name(),
            RequestStatus.RETURNED.name(), RequestStatus.APPROVED.name(), RequestStatus.PAYING.name(),
            RequestStatus.PAYMENT_FAILED.name());

    private final PurchaseRequestMapper requestMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final ApprovalService approvalService;

    public DashboardSummary summary(AuthUser user) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (RequestStatus status : RequestStatus.values()) {
            counts.put(status.name(), 0L);
        }
        long totalCount = 0;
        BigDecimal activeAmount = BigDecimal.ZERO;
        for (StatusAggregate aggregate : requestMapper.aggregateMine(user.getId())) {
            counts.put(aggregate.getStatus(), aggregate.getCnt());
            totalCount += aggregate.getCnt();
            if (ACTIVE_STATUSES.contains(aggregate.getStatus()) && aggregate.getAmount() != null) {
                activeAmount = activeAmount.add(aggregate.getAmount());
            }
        }
        long todoCount = user.hasPermission(Roles.PERM_REQUEST_APPROVE) ? approvalService.todoCount(user) : 0;
        long processedCount = user.hasPermission(Roles.PERM_REQUEST_APPROVE) ? approvalService.historyCount(user) : 0;
        long paymentActionCount = user.hasPermission(Roles.PERM_PAYMENT_VIEW) ? paymentOrderMapper.countActionablePayments() : 0;
        return new DashboardSummary(counts, totalCount, activeAmount, todoCount, processedCount, paymentActionCount,
                requestMapper.searchMine(user.getId(), null, null, null, null, 0, 5));
    }
}
