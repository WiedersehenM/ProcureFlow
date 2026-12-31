package com.procureflow.gateway;

import java.math.BigDecimal;

public record PaymentInstruction(
        String paymentNo,
        String requestNo,
        BigDecimal amount,
        String payeeName,
        String payeeBank,
        String payeeAccount,
        Integer attemptNo) {
}
