package com.procureflow.service;

import com.procureflow.config.PaymentProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class PaymentSignatureService {

    public static final String SIGNATURE_HEADER = "X-Mock-Signature";
    public static final String TIMESTAMP_HEADER = "X-Mock-Timestamp";

    private final PaymentProperties properties;

    /**
     * Calls the mock gateway with the callback signature. The message signed is
     * {@code timestamp + "." + rawRequestBody}; this helper is also used by tests to forge valid callbacks.
     */
    public String sign(String timestamp, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getCallbackSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            mac.update(rawBody);
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (Exception e) {
            throw new IllegalStateException("Unable to sign callback", e);
        }
    }

    public boolean verify(String timestamp, byte[] rawBody, String signature) {
        if (timestamp == null || timestamp.isBlank() || signature == null || signature.isBlank()) {
            return false;
        }
        long sentAt;
        try {
            sentAt = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        long toleranceMillis = properties.getCallbackToleranceSeconds() * 1000L;
        if (Math.abs(System.currentTimeMillis() - sentAt) > toleranceMillis) {
            return false;
        }
        String expected = sign(timestamp.trim(), rawBody);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }
}
