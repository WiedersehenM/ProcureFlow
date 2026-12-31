package com.procureflow.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "procureflow.payment.reconcile.enabled", havingValue = "true", matchIfMissing = true)
public class ReconciliationScheduler {

    private final ReconcileService reconcileService;

    @Scheduled(fixedDelayString = "${procureflow.payment.reconcile.fixed-delay-ms:5000}")
    public void reconcile() {
        try {
            int applied = reconcileService.reconcileDue();
            if (applied > 0) {
                log.info("Reconciliation applied {} payment result(s)", applied);
            }
        } catch (Exception e) {
            log.warn("Scheduled reconciliation iteration failed: {}", e.getMessage());
        }
    }
}
