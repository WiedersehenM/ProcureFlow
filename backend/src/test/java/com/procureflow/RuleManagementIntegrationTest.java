package com.procureflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.procureflow.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RuleManagementIntegrationTest extends IntegrationTestSupport {

    @Test
    void ruleCrudDepartmentPrecedenceSnapshotIsolationAndAudit() throws Exception {
        String admin = login("admin");
        String applicant = login("zhangsan");
        String financeManager = login("finance_mgr");

        JsonNode departments = ok(HttpMethod.GET, "/api/meta/departments", applicant, null);
        Long rdId = null;
        for (JsonNode department : departments) {
            if ("RD".equals(department.path("code").asText())) {
                rdId = department.path("id").asLong();
            }
        }
        assertThat(rdId).isNotNull();

        // Only administrators may manage rules.
        assertThat(call(HttpMethod.GET, "/api/approval-rules", applicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/approval-rules", financeManager, null).status()).isEqualTo(403);
        JsonNode initialRules = ok(HttpMethod.GET, "/api/approval-rules", admin, null);
        assertThat(initialRules).hasSize(3);
        assertThat(initialRules.toString()).contains("日常小额采购", "常规采购审批", "重大采购审批");
        assertThat(initialRules.get(0).path("version").asInt()).isEqualTo(1);

        Map<String, Object> special = rulePayload("研发部小额专项审批", rdId, "0.00", "5000.00", true,
                List.of(node("部门负责人审批", "DEPT_MANAGER"), node("财务复核", "FINANCE_REVIEWER")));
        JsonNode createdRule = ok(HttpMethod.POST, "/api/approval-rules", admin, special);
        long specialId = createdRule.path("id").asLong();
        assertThat(createdRule.path("version").asInt()).isEqualTo(1);
        assertThat(createdRule.path("departmentName").asText()).isEqualTo("研发部");
        assertThat(createdRule.path("nodes")).hasSize(2);
        assertThat(createdRule.path("enabled").asBoolean()).isTrue();

        // Overlapping ranges in the same department, and invalid role/range inputs, are rejected.
        Map<String, Object> overlap = rulePayload("冲突规则", rdId, "4000.00", "6000.00", true,
                List.of(node("部门负责人审批", "DEPT_MANAGER")));
        ApiResult overlapResult = call(HttpMethod.POST, "/api/approval-rules", admin, overlap);
        assertThat(overlapResult.status()).isEqualTo(409);
        assertThat(overlapResult.message()).contains("重叠");
        Map<String, Object> invalidRole = rulePayload("非法角色规则", rdId, "8000.00", "9000.00", true,
                List.of(node("普通员工审批", "EMPLOYEE")));
        assertThat(call(HttpMethod.POST, "/api/approval-rules", admin, invalidRole).status()).isEqualTo(400);
        Map<String, Object> invalidRange = rulePayload("非法区间规则", rdId, "9000.00", "8000.00", true,
                List.of(node("部门负责人审批", "DEPT_MANAGER")));
        assertThat(call(HttpMethod.POST, "/api/approval-rules", admin, invalidRange).status()).isEqualTo(400);
        assertThat(ok(HttpMethod.GET, "/api/meta/departments", applicant, null)).isNotNull();

        // A department-specific rule takes precedence over a global rule for the same amount.
        JsonNode draft1 = createDraft(applicant, "研发部专项规则验证采购一", 1000.00);
        JsonNode submitted1 = submit(applicant, draft1.path("id").asLong(), draft1.path("version").asInt());
        long request1Id = draft1.path("id").asLong();
        assertThat(submitted1.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("研发部小额专项审批");
        assertThat(submitted1.path("ruleSnapshot").path("ruleVersion").asInt()).isEqualTo(1);
        assertThat(submitted1.path("ruleSnapshot").path("nodes")).hasSize(2);
        assertThat(submitted1.path("tasks")).hasSize(2);
        assertThat(submitted1.path("ruleId").asLong()).isEqualTo(specialId);

        // Updating a rule creates a new version; the in-flight request keeps its original snapshot and task chain.
        special.put("name", "研发部小额专项审批（升级）");
        special.put("nodes", List.of(node("部门负责人审批", "DEPT_MANAGER"), node("财务复核", "FINANCE_REVIEWER"),
                node("财务负责人审批", "FINANCE_MANAGER")));
        special.put("version", 1);
        JsonNode updatedRule = ok(HttpMethod.PUT, "/api/approval-rules/" + specialId, admin, special);
        assertThat(updatedRule.path("version").asInt()).isEqualTo(2);
        assertThat(updatedRule.path("nodes")).hasSize(3);
        assertThat(updatedRule.path("name").asText()).contains("升级");
        // Stale version update is rejected with optimistic conflict.
        assertThat(call(HttpMethod.PUT, "/api/approval-rules/" + specialId, admin, special).status()).isEqualTo(409);

        JsonNode oldRequest = detail(applicant, request1Id);
        assertThat(oldRequest.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("研发部小额专项审批");
        assertThat(oldRequest.path("ruleSnapshot").path("ruleVersion").asInt()).isEqualTo(1);
        assertThat(oldRequest.path("ruleSnapshot").path("nodes")).hasSize(2);
        assertThat(oldRequest.path("tasks")).hasSize(2);
        assertThat(oldRequest.path("ruleVersion").asInt()).isEqualTo(1);

        JsonNode draft2 = createDraft(applicant, "研发部专项规则验证采购二", 1000.00);
        JsonNode submitted2 = submit(applicant, draft2.path("id").asLong(), draft2.path("version").asInt());
        assertThat(submitted2.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("研发部小额专项审批（升级）");
        assertThat(submitted2.path("ruleSnapshot").path("ruleVersion").asInt()).isEqualTo(2);
        assertThat(submitted2.path("ruleSnapshot").path("nodes")).hasSize(3);
        assertThat(submitted2.path("tasks")).hasSize(3);

        // Disabling the department rule falls back to the global rule; existing requests still use their snapshots.
        JsonNode disabled = ok(HttpMethod.PATCH, "/api/approval-rules/" + specialId + "/status", admin,
                Map.of("enabled", false, "version", 2));
        assertThat(disabled.path("enabled").asBoolean()).isFalse();
        assertThat(disabled.path("version").asInt()).isEqualTo(3);
        JsonNode draft3 = createDraft(applicant, "停用专项规则后回退全局采购", 1000.00);
        JsonNode submitted3 = submit(applicant, draft3.path("id").asLong(), draft3.path("version").asInt());
        assertThat(submitted3.path("ruleSnapshot").path("ruleName").asText()).isEqualTo("日常小额采购");
        assertThat(submitted3.path("ruleVersion").asInt()).isEqualTo(1);
        assertThat(submitted3.path("tasks")).hasSize(1);
        assertThat(detail(applicant, request1Id).path("ruleSnapshot").path("nodes")).hasSize(2);

        // Rule operations are recorded in the append-only audit trail and visible only to AUDIT_VIEW roles.
        JsonNode audit = ok(HttpMethod.GET, "/api/audit-logs?keyword=审批规则&page=1&size=20", admin, null);
        assertThat(audit.path("total").asLong()).isEqualTo(3);
        assertThat(audit.path("items").toString()).contains("RULE_CREATED", "RULE_UPDATED", "RULE_STATUS_CHANGED");
        assertThat(call(HttpMethod.GET, "/api/audit-logs", applicant, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, "/api/audit-logs", login("cashier"), null).status()).isEqualTo(403);
        JsonNode financeAudit = ok(HttpMethod.GET, "/api/audit-logs?action=RULE_UPDATED", financeManager, null);
        assertThat(financeAudit.path("total").asLong()).isEqualTo(1);
    }

    private Map<String, Object> rulePayload(String name, Long departmentId, String min, String max, boolean enabled,
                                            List<Map<String, Object>> nodes) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("departmentId", departmentId);
        payload.put("minAmount", new BigDecimal(min));
        payload.put("maxAmount", new BigDecimal(max));
        payload.put("nodes", new ArrayList<>(nodes));
        payload.put("enabled", enabled);
        return payload;
    }

    private Map<String, Object> node(String name, String role) {
        return Map.of("nodeName", name, "approverRole", role);
    }
}
