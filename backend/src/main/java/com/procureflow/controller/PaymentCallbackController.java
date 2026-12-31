package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.dto.payment.PaymentApplyOutcome;
import com.procureflow.service.PaymentCallbackService;
import com.procureflow.service.PaymentSignatureService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments/callbacks")
@RequiredArgsConstructor
public class PaymentCallbackController {

    private final PaymentCallbackService callbackService;

    @PostMapping("/payment")
    public ApiResponse<PaymentApplyOutcome> paymentResult(
            @RequestBody byte[] rawBody,
            @RequestHeader(value = PaymentSignatureService.SIGNATURE_HEADER, required = false) String signature,
            @RequestHeader(value = PaymentSignatureService.TIMESTAMP_HEADER, required = false) String timestamp) {
        PaymentApplyOutcome outcome = callbackService.handle(rawBody, signature, timestamp);
        return new ApiResponse<>(0, "callback accepted", outcome);
    }
}
