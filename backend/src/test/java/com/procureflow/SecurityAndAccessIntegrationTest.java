package com.procureflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureflow.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityAndAccessIntegrationTest extends IntegrationTestSupport {

    @Test
    void authenticationProfileAndRoleBasedAccessControl() throws Exception {
        assertThat(call(HttpMethod.POST, "/api/auth/login", null,
                Map.of("username", "zhangsan", "password", "wrong-password")).status()).isEqualTo(401);
        assertThat(call(HttpMethod.GET, "/api/auth/me", null, null).status()).isEqualTo(401);
        assertThat(call(HttpMethod.GET, "/api/auth/me", "invalid.jwt.token", null).status()).isEqualTo(401);

        String applicant = login("zhangsan");
        String cashier = login("cashier");
        String financeManager = login("finance_mgr");
        String manager = login("lisi");
        String admin = login("admin");
        String anotherApplicant = login("wangwu");

        JsonNode me = ok(HttpMethod.GET, "/api/auth/me", applicant, null);
        assertThat(me.path("username").asText()).isEqualTo("zhangsan");
        assertThat(me.path("departmentName").asText()).isEqualTo("研发部");
        assertThat(me.path("roles").toString()).contains("EMPLOYEE");
        assertThat(me.path("permissions").toString()).contains("REQUEST_CREATE").doesNotContain("RULE_MANAGE");

        JsonNode cashierMe = ok(HttpMethod.GET, "/api/auth/me", cashier, null);
        assertThat(cashierMe.path("roles").toString()).contains("CASHIER");
        assertThat(cashierMe.path("permissions").toString()).contains("PAYMENT_VIEW", "PAYMENT_EXECUTE");

        // Applicants cannot manage rules, read the payment queue, view global audit logs, or execute payments.
        assertThat(call(HttpMethod.GET, "/api/approval-rules", applicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/payments", applicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/audit-logs", applicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/payments/requests/1", applicant, null).status()).isEqualTo(403);
        // Cashier cannot create requests or manage rules; manager cannot configure rules or execute payments.
        assertThat(call(HttpMethod.POST, "/api/requests", cashier, draftPayload("出纳越权创建", 100)).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/approval-rules", cashier, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/approval-rules", manager, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/payments/requests/1", manager, null).status()).isEqualTo(403);
        // Finance manager may view payments and audit logs, but only cashier may execute payments.
        assertThat(call(HttpMethod.GET, "/api/payments", financeManager, null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.GET, "/api/audit-logs", financeManager, null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.POST, "/api/payments/requests/1", financeManager, null).status()).isEqualTo(403);
        // Admin manages rules and can view payments, but does not implicitly get employee or cashier actions.
        assertThat(call(HttpMethod.GET, "/api/approval-rules", admin, null).status()).isEqualTo(200);
        assertThat(call(HttpMethod.POST, "/api/requests", admin, draftPayload("管理员越权创建", 100)).status()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/api/payments/requests/1", admin, null).status()).isEqualTo(403);

        // Drafts are private to their owner; other applicants and finance staff cannot open them.
        JsonNode privateDraft = createDraft(applicant, "研发部内部机密采购草稿", 888.00);
        long draftId = privateDraft.path("id").asLong();
        assertThat(call(HttpMethod.GET, "/api/requests/" + draftId, anotherApplicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/requests/" + draftId, login("finance"), null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.PUT, "/api/requests/" + draftId, anotherApplicant,
                draftPayload("篡改他人草稿", 1.00)).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/requests/" + draftId, applicant, null).status()).isEqualTo(200);

        // "My requests" only contains the current user's data with filtering and pagination.
        JsonNode secondDraft = createDraft(applicant, "市场活动物料采购草稿", 399.00);
        assertThat(secondDraft.path("requestNo").asText()).startsWith("PR");
        JsonNode page = ok(HttpMethod.GET, "/api/requests/mine?page=1&size=1", applicant, null);
        assertThat(page.path("total").asLong()).isEqualTo(2);
        assertThat(page.path("pages").asLong()).isEqualTo(2);
        assertThat(page.path("items")).hasSize(1);
        JsonNode filtered = ok(HttpMethod.GET, "/api/requests/mine?status=DRAFT&keyword=机密", applicant, null);
        assertThat(filtered.path("total").asLong()).isEqualTo(1);
        assertThat(filtered.path("items").get(0).path("title").asText()).contains("机密");
        JsonNode otherMine = ok(HttpMethod.GET, "/api/requests/mine", anotherApplicant, null);
        assertThat(otherMine.path("total").asLong()).isZero();
        assertThat(call(HttpMethod.GET, "/api/requests/mine?status=NOT_A_STATUS", applicant, null).status()).isEqualTo(400);

        // Dashboard returns real personal and role-specific aggregates.
        JsonNode dashboard = ok(HttpMethod.GET, "/api/dashboard/summary", applicant, null);
        assertThat(dashboard.path("myTotalCount").asLong()).isEqualTo(2);
        assertThat(dashboard.path("myStatusCounts").path("DRAFT").asLong()).isEqualTo(2);
        assertThat(dashboard.path("todoCount").asLong()).isZero();
        JsonNode cashierDashboard = ok(HttpMethod.GET, "/api/dashboard/summary", cashier, null);
        assertThat(cashierDashboard.path("paymentActionCount").asLong()).isZero();
    }
}
