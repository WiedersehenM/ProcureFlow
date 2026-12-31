package com.procureflow.gateway;

public interface PaymentGatewayClient {

    GatewaySubmitResponse submit(PaymentInstruction instruction);

    GatewayQueryResponse query(String paymentNo);
}
