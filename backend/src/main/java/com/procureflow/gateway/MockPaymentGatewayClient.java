package com.procureflow.gateway;

import com.procureflow.config.PaymentProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;

@Slf4j
@Component
public class MockPaymentGatewayClient implements PaymentGatewayClient {

    private final PaymentProperties properties;
    private final RestClient restClient;

    public MockPaymentGatewayClient(PaymentProperties properties) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getConnectTimeoutMs()))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(properties.getReadTimeoutMs()));
        this.restClient = RestClient.builder()
                .baseUrl(properties.getGatewayUrl())
                .requestFactory(requestFactory)
                .defaultHeader("X-Api-Key", properties.getGatewayApiKey())
                .build();
    }

    @Override
    public GatewaySubmitResponse submit(PaymentInstruction instruction) {
        try {
            GatewaySubmitResponse response = restClient.post()
                    .uri("/payments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(instruction)
                    .retrieve()
                    .body(GatewaySubmitResponse.class);
            if (response == null) {
                throw new PaymentGatewayException("支付网关返回空响应");
            }
            return response;
        } catch (RestClientResponseException e) {
            throw new PaymentGatewayException("支付网关拒绝指令（HTTP " + e.getStatusCode().value() + "）："
                    + shortBody(e.getResponseBodyAsString()), e);
        } catch (RestClientException e) {
            log.warn("Payment gateway submit failed: {}", e.getMessage());
            throw new PaymentGatewayException("支付网关连接失败或响应超时", e);
        }
    }

    @Override
    public GatewayQueryResponse query(String paymentNo) {
        try {
            GatewayQueryResponse response = restClient.get()
                    .uri("/payments/{paymentNo}", paymentNo)
                    .retrieve()
                    .body(GatewayQueryResponse.class);
            if (response == null) {
                throw new PaymentGatewayException("支付网关返回空响应");
            }
            return response;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) {
                return new GatewayQueryResponse(paymentNo, "NOT_FOUND", null, null, null, null, null);
            }
            throw new PaymentGatewayException("支付网关查询失败（HTTP " + e.getStatusCode().value() + "）："
                    + shortBody(e.getResponseBodyAsString()), e);
        } catch (RestClientException e) {
            log.warn("Payment gateway query failed: {}", e.getMessage());
            throw new PaymentGatewayException("支付网关连接失败或响应超时", e);
        }
    }

    private String shortBody(String body) {
        if (body == null || body.isBlank()) {
            return "无响应内容";
        }
        String compact = body.replaceAll("\\s+", " ").trim();
        return compact.length() > 180 ? compact.substring(0, 180) + "..." : compact;
    }
}
