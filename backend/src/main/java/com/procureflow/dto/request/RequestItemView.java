package com.procureflow.dto.request;

import java.math.BigDecimal;

public record RequestItemView(
        Long id,
        Integer lineNo,
        String itemName,
        String specification,
        String unit,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal subtotal) {
}
