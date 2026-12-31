package com.procureflow.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.procureflow.common.BusinessException;
import com.procureflow.common.TraceContext;
import com.procureflow.dto.payment.PaymentApplyOutcome;
import com.procureflow.dto.payment.PaymentCallbackPayload;
import com.procureflow.entity.PaymentCallbackLog;
import com.procureflow.mapper.PaymentCallbackLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentCallbackService {

    private final PaymentSignatureService signatureService;
    private final PaymentCallbackLogMapper callbackLogMapper;
    private final PaymentResultService resultService;
    private final ObjectMapper objectMapper;

    /**
     * Not transactional on purpose: rejected/duplicate receipts must remain visible in the callback log
     * even when no business state changes. The business state change itself is atomic in PaymentResultService.
     */
    public PaymentApplyOutcome handle(byte[] rawBody, String signature, String timestamp) {
        LocalDateTime now = LocalDateTime.now();
        String raw = new String(rawBody == null ? new byte[0] : rawBody, StandardCharsets.UTF_8);
        JsonNode node = null;
        try {
            node = objectMapper.readTree(raw);
        } catch (Exception ignored) {
            // logged below as rejected or invalid payload
        }
        String looseEventId = text(node, "eventId");
        String loosePaymentNo = text(node, "paymentNo");
        if (rawBody == null || !signatureService.verify(timestamp, rawBody, signature)) {
            PaymentCallbackLog rejected = new PaymentCallbackLog();
            rejected.setEventId(looseEventId);
            rejected.setPaymentNo(loosePaymentNo);
            rejected.setRawPayload(raw.length() > 30000 ? raw.substring(0, 30000) : raw);
            rejected.setSignatureValid(0);
            rejected.setProcessStatus("REJECTED_SIGNATURE");
            rejected.setResultMessage("回调签名无效或时间戳超出允许范围，已拒绝处理");
            rejected.setOrigin("CALLBACK");
            rejected.setTraceId(TraceContext.traceId());
            rejected.setReceivedAt(now);
            rejected.setProcessedAt(now);
            callbackLogMapper.insert(rejected);
            throw BusinessException.unauthorized("回调验签失败或时间戳已过期");
        }
        PaymentCallbackPayload payload;
        try {
            payload = objectMapper.readValue(raw, PaymentCallbackPayload.class);
        } catch (JsonProcessingException e) {
            PaymentCallbackLog bad = new PaymentCallbackLog();
            bad.setEventId(looseEventId);
            bad.setPaymentNo(loosePaymentNo);
            bad.setRawPayload(raw.length() > 30000 ? raw.substring(0, 30000) : raw);
            bad.setSignatureValid(1);
            bad.setProcessStatus("IGNORED");
            bad.setResultMessage("回调报文格式错误，无法解析");
            bad.setOrigin("CALLBACK");
            bad.setTraceId(TraceContext.traceId());
            bad.setReceivedAt(now);
            bad.setProcessedAt(LocalDateTime.now());
            callbackLogMapper.insert(bad);
            throw BusinessException.badRequest("回调报文格式错误");
        }
        PaymentCallbackLog receipt = new PaymentCallbackLog();
        receipt.setEventId(payload.eventId());
        receipt.setPaymentNo(payload.paymentNo());
        receipt.setRawPayload(raw.length() > 30000 ? raw.substring(0, 30000) : raw);
        receipt.setSignatureValid(1);
        receipt.setProcessStatus("RECEIVED");
        receipt.setOrigin("CALLBACK");
        receipt.setTraceId(TraceContext.traceId());
        receipt.setReceivedAt(now);
        callbackLogMapper.insert(receipt);
        try {
            PaymentApplyOutcome outcome = resultService.applyCallback(payload);
            callbackLogMapper.finish(receipt.getId(), outcome.status(), truncate(outcome.message(), 500), LocalDateTime.now());
            return outcome;
        } catch (RuntimeException e) {
            log.error("Callback processing failed: eventId={}, paymentNo={}", payload.eventId(), payload.paymentNo(), e);
            callbackLogMapper.finish(receipt.getId(), "FAILED", truncate(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 500),
                    LocalDateTime.now());
            throw e;
        }
    }

    private String text(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        String value = node.get(field).asText();
        return StringUtils.hasText(value) ? truncate(value, 128) : null;
    }

    private String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
