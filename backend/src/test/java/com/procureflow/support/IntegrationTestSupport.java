package com.procureflow.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.config.DemoDataInitializer;
import com.procureflow.gateway.PaymentGatewayClient;
import com.procureflow.service.PaymentSignatureService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PaymentSignatureService signatureService;

    @MockBean
    protected PaymentGatewayClient gatewayClient;

    @BeforeEach
    void cleanBusinessDataAndMocks() {
        jdbcTemplate.update("DELETE FROM payment_callback_log");
        jdbcTemplate.update("DELETE FROM payment_processed_event");
        jdbcTemplate.update("DELETE FROM audit_log");
        jdbcTemplate.update("DELETE FROM payment_order");
        jdbcTemplate.update("DELETE FROM purchase_request");
        reset(gatewayClient);
    }

    protected record ApiResult(int status, JsonNode body) {
        public JsonNode data() {
            return body == null ? null : body.path("data");
        }

        public String message() {
            return body == null ? null : body.path("message").asText();
        }
    }

    protected ApiResult call(HttpMethod method, String url, String token, Object payload) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, url)
                .accept(MediaType.APPLICATION_JSON);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (payload != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(payload));
        }
        MvcResult result = mockMvc.perform(builder).andReturn();
        String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode body = content.isBlank() ? null : objectMapper.readTree(content);
        return new ApiResult(result.getResponse().getStatus(), body);
    }

    protected JsonNode ok(HttpMethod method, String url, String token, Object payload) throws Exception {
        ApiResult result = call(method, url, token, payload);
        assertThat(result.status()).as("HTTP status, body=%s", result.body()).isBetween(200, 299);
        assertThat(result.body().path("code").asInt()).as("API code, body=%s", result.body()).isZero();
        return result.data();
    }

    protected String login(String username) throws Exception {
        ApiResult result = call(HttpMethod.POST, "/api/auth/login", null,
                Map.of("username", username, "password", DemoDataInitializer.DEMO_PASSWORD));
        assertThat(result.status()).as("login status for %s, body=%s", username, result.body()).isEqualTo(200);
        return result.data().path("token").asText();
    }

    protected Map<String, Object> draftPayload(String title, Object unitPrice) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("purpose", "用于研发团队日常办公与项目交付");
        payload.put("payeeName", "云启科技（上海）有限公司");
        payload.put("payeeBank", "招商银行上海张江支行");
        payload.put("payeeAccount", "6222020202020000");
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("itemName", "企业级云服务器套餐");
        item.put("specification", "8 核 16G，含一年技术支持");
        item.put("unit", "套");
        item.put("quantity", 1);
        item.put("unitPrice", unitPrice);
        items.add(item);
        payload.put("items", items);
        return payload;
    }

    protected JsonNode createDraft(String token, String title, Object unitPrice) throws Exception {
        return ok(HttpMethod.POST, "/api/requests", token, draftPayload(title, unitPrice));
    }

    protected JsonNode submit(String token, long requestId, int version) throws Exception {
        return ok(HttpMethod.POST, "/api/requests/" + requestId + "/submit", token, Map.of("version", version));
    }

    protected JsonNode detail(String token, long requestId) throws Exception {
        return ok(HttpMethod.GET, "/api/requests/" + requestId, token, null);
    }

    protected JsonNode todo(String token) throws Exception {
        return ok(HttpMethod.GET, "/api/approvals/todo?page=1&size=20", token, null);
    }

    protected long findTaskId(JsonNode requestDetail, String nodeName) {
        for (JsonNode task : requestDetail.path("tasks")) {
            if (nodeName.equals(task.path("nodeName").asText()) && "PENDING".equals(task.path("status").asText())) {
                return task.path("id").asLong();
            }
        }
        throw new AssertionError("Pending task not found: " + nodeName);
    }

    protected Map<String, Object> decision(String action, int version, String comment) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("action", action);
        body.put("version", version);
        body.put("comment", comment);
        return body;
    }

    protected ApiResult callback(String rawJson, String signature, String timestamp) throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.POST, "/api/payments/callbacks/payment")
                .contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                .content(rawJson.getBytes(StandardCharsets.UTF_8));
        if (signature != null) {
            builder.header("X-Mock-Signature", signature);
        }
        if (timestamp != null) {
            builder.header("X-Mock-Timestamp", timestamp);
        }
        MvcResult result = mockMvc.perform(builder).andReturn();
        String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new ApiResult(result.getResponse().getStatus(), content.isBlank() ? null : objectMapper.readTree(content));
    }

    protected ApiResult sendSignedCallback(Map<String, Object> payload) throws Exception {
        String raw = objectMapper.writeValueAsString(payload);
        String timestamp = String.valueOf(System.currentTimeMillis());
        return callback(raw, signatureService.sign(timestamp, raw.getBytes(StandardCharsets.UTF_8)), timestamp);
    }

    protected Map<String, Object> callbackPayload(String eventId, String paymentNo, String requestNo, String status,
                                                  Object amount, int attemptNo) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId);
        payload.put("eventType", "PAYMENT_RESULT");
        payload.put("paymentNo", paymentNo);
        payload.put("requestNo", requestNo);
        payload.put("status", status);
        payload.put("amount", amount);
        payload.put("attemptNo", attemptNo);
        payload.put("failureCode", null);
        payload.put("failureReason", null);
        payload.put("occurredAt", "2026-12-31T09:00:00Z");
        return payload;
    }
}
