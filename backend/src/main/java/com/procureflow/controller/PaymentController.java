package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.common.PageResult;
import com.procureflow.dto.payment.PaymentQueueView;
import com.procureflow.entity.PaymentCallbackLog;
import com.procureflow.entity.PaymentOrder;
import com.procureflow.security.SecurityUtils;
import com.procureflow.service.PaymentService;
import com.procureflow.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final ReconcileService reconcileService;

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ApiResponse<PageResult<PaymentQueueView>> queue(@RequestParam(required = false) String status,
                                                          @RequestParam(required = false) String keyword,
                                                          @RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(paymentService.queue(status, keyword, page, size));
    }

    @PostMapping("/requests/{requestId}")
    @PreAuthorize("hasAuthority('PAYMENT_EXECUTE')")
    public ApiResponse<PaymentOrder> initiate(@PathVariable Long requestId) {
        PaymentOrder payment = paymentService.initiate(requestId, SecurityUtils.currentUser());
        String message = payment.getLastError() == null ? "付款指令已提交至支付网关，等待异步回调"
                : "付款记录已创建，但指令下发异常，系统将通过主动对账补偿";
        return ApiResponse.ok(message, payment);
    }

    @PostMapping("/{paymentNo}/retry")
    @PreAuthorize("hasAuthority('PAYMENT_EXECUTE')")
    public ApiResponse<PaymentOrder> retry(@PathVariable String paymentNo) {
        PaymentOrder payment = paymentService.retry(paymentNo, SecurityUtils.currentUser());
        String message = payment.getLastError() == null ? "重试付款指令已提交至支付网关，等待异步回调"
                : "重试记录已创建，但指令下发异常，系统将通过主动对账补偿";
        return ApiResponse.ok(message, payment);
    }

    @PostMapping("/{paymentNo}/sync")
    @PreAuthorize("hasAuthority('PAYMENT_EXECUTE')")
    public ApiResponse<PaymentOrder> sync(@PathVariable String paymentNo) {
        PaymentOrder payment = reconcileService.manualSync(paymentNo, SecurityUtils.currentUser());
        String message = switch (payment.getStatus()) {
            case "SUCCESS" -> "对账完成：网关确认付款成功";
            case "FAILED" -> "对账完成：网关返回付款失败";
            default -> payment.getLastError() == null ? "已向支付网关查询，付款仍在处理中" : "同步已完成，网关状态待确认";
        };
        return ApiResponse.ok(message, payment);
    }

    @GetMapping("/{paymentNo}/callbacks")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ApiResponse<List<PaymentCallbackLog>> callbacks(@PathVariable String paymentNo) {
        return ApiResponse.ok(paymentService.callbacks(paymentNo, SecurityUtils.currentUser()));
    }
}
