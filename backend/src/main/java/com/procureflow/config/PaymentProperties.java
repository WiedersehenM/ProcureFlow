package com.procureflow.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "procureflow.payment")
public class PaymentProperties {
    private String gatewayUrl = "http://localhost:8090";
    private String gatewayApiKey = "procureflow-gateway-key";
    private String callbackSecret = "procureflow-callback-secret-change-me";
    private long callbackToleranceSeconds = 300;
    private int maxAttempts = 3;
    private int connectTimeoutMs = 2000;
    private int readTimeoutMs = 4000;
    private Reconcile reconcile = new Reconcile();

    @Data
    public static class Reconcile {
        private boolean enabled = true;
        private long staleAfterSeconds = 8;
        private long fixedDelayMs = 5000;
        private int batchSize = 50;
    }
}
