package biz.craftline.server.feature.paymentmanagement.domain.service;

import biz.craftline.server.feature.paymentmanagement.api.request.InitiatePaymentRequest;
import biz.craftline.server.feature.paymentmanagement.api.response.InitiatePaymentResponse;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentTransaction;

public interface PaymentService {
    InitiatePaymentResponse initiate(InitiatePaymentRequest req) throws Exception;

    PaymentTransaction confirm(String providerPaymentId);

    PaymentTransaction settleRazorpay(Long orderId, String razorpayOrderId, String paymentId, String signature);

    PaymentTransaction settleStripeSession(Long orderId, String sessionId);

    PaymentTransaction refund(String providerPaymentId, Long amountMinorUnits);
}
