package com.procureflow.domain;

public final class AuditActions {
    public static final String REQUEST_CREATED = "REQUEST_CREATED";
    public static final String REQUEST_UPDATED = "REQUEST_UPDATED";
    public static final String REQUEST_SUBMITTED = "REQUEST_SUBMITTED";
    public static final String REQUEST_RESUBMITTED = "REQUEST_RESUBMITTED";
    public static final String REQUEST_WITHDRAWN = "REQUEST_WITHDRAWN";
    public static final String APPROVAL_APPROVED = "APPROVAL_APPROVED";
    public static final String APPROVAL_REJECTED = "APPROVAL_REJECTED";
    public static final String APPROVAL_RETURNED = "APPROVAL_RETURNED";
    public static final String PAYMENT_INITIATED = "PAYMENT_INITIATED";
    public static final String PAYMENT_RETRY = "PAYMENT_RETRY";
    public static final String PAYMENT_SUCCESS = "PAYMENT_SUCCESS";
    public static final String PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String PAYMENT_SYNC = "PAYMENT_SYNC";
    public static final String PAYMENT_GATEWAY_ERROR = "PAYMENT_GATEWAY_ERROR";
    public static final String RULE_CREATED = "RULE_CREATED";
    public static final String RULE_UPDATED = "RULE_UPDATED";
    public static final String RULE_STATUS_CHANGED = "RULE_STATUS_CHANGED";

    private AuditActions() {
    }
}
