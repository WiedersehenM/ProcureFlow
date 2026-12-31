package com.procureflow.dto.dashboard;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class StatusAggregate {
    private String status;
    private long cnt;
    private BigDecimal amount;
}
