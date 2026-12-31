package com.procureflow.domain;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Roles {
    public static final String EMPLOYEE = "EMPLOYEE";
    public static final String DEPT_MANAGER = "DEPT_MANAGER";
    public static final String FINANCE_REVIEWER = "FINANCE_REVIEWER";
    public static final String FINANCE_MANAGER = "FINANCE_MANAGER";
    public static final String CASHIER = "CASHIER";
    public static final String ADMIN = "ADMIN";

    public static final String PERM_REQUEST_CREATE = "REQUEST_CREATE";
    public static final String PERM_REQUEST_APPROVE = "REQUEST_APPROVE";
    public static final String PERM_RULE_MANAGE = "RULE_MANAGE";
    public static final String PERM_PAYMENT_VIEW = "PAYMENT_VIEW";
    public static final String PERM_PAYMENT_EXECUTE = "PAYMENT_EXECUTE";
    public static final String PERM_AUDIT_VIEW = "AUDIT_VIEW";

    public static final List<String> APPROVER_ROLES = List.of(DEPT_MANAGER, FINANCE_REVIEWER, FINANCE_MANAGER);
    public static final List<String> ALL = List.of(EMPLOYEE, DEPT_MANAGER, FINANCE_REVIEWER, FINANCE_MANAGER, CASHIER, ADMIN);

    private Roles() {
    }

    public static Set<String> permissionsOf(Set<String> roles) {
        Set<String> permissions = new LinkedHashSet<>();
        if (roles.contains(EMPLOYEE)) {
            permissions.add(PERM_REQUEST_CREATE);
        }
        if (roles.contains(DEPT_MANAGER)) {
            permissions.add(PERM_REQUEST_CREATE);
            permissions.add(PERM_REQUEST_APPROVE);
        }
        if (roles.contains(FINANCE_REVIEWER)) {
            permissions.add(PERM_REQUEST_APPROVE);
            permissions.add(PERM_PAYMENT_VIEW);
        }
        if (roles.contains(FINANCE_MANAGER)) {
            permissions.add(PERM_REQUEST_APPROVE);
            permissions.add(PERM_PAYMENT_VIEW);
            permissions.add(PERM_AUDIT_VIEW);
        }
        if (roles.contains(CASHIER)) {
            permissions.add(PERM_PAYMENT_VIEW);
            permissions.add(PERM_PAYMENT_EXECUTE);
        }
        if (roles.contains(ADMIN)) {
            permissions.add(PERM_RULE_MANAGE);
            permissions.add(PERM_PAYMENT_VIEW);
            permissions.add(PERM_AUDIT_VIEW);
        }
        return permissions;
    }

    public static boolean isApproverRole(String role) {
        return APPROVER_ROLES.contains(role);
    }
}
