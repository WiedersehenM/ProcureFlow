package com.procureflow.domain;

import java.util.EnumSet;
import java.util.Set;

public enum RequestStatus {
    DRAFT,
    PENDING_APPROVAL,
    RETURNED,
    REJECTED,
    WITHDRAWN,
    APPROVED,
    PAYING,
    PAYMENT_FAILED,
    PAID;

    public static final Set<String> EDITABLE = EnumSet.of(DRAFT, RETURNED).stream().map(Enum::name).collect(java.util.stream.Collectors.toSet());
    public static final Set<String> PAYMENT_STAGE = EnumSet.of(APPROVED, PAYING, PAYMENT_FAILED, PAID).stream().map(Enum::name).collect(java.util.stream.Collectors.toSet());
    public static final Set<String> SUBMITTED = EnumSet.of(PENDING_APPROVAL, RETURNED, REJECTED, WITHDRAWN, APPROVED, PAYING, PAYMENT_FAILED, PAID).stream().map(Enum::name).collect(java.util.stream.Collectors.toSet());

    public static boolean isValid(String value) {
        for (RequestStatus s : values()) {
            if (s.name().equals(value)) {
                return true;
            }
        }
        return false;
    }
}
