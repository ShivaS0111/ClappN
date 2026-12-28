package biz.craftline.server.feature.paymentmanagement.application.service;

import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentTransaction;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentOrderSyncServiceTest {

    @Test
    void failedAttemptDoesNotReplacePaidOrder() {
        OrderRepository orders = mock(OrderRepository.class);
        PaymentInfoEntity info = new PaymentInfoEntity();
        info.setPaymentMethod("RAZORPAY");
        info.setStatus("PAYMENT_COMPLETED");
        OrderEntity order = new OrderEntity();
        order.setId(10L);
        order.setPaymentInfo(info);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.of(order));

        new PaymentOrderSyncService(orders).syncFromTransaction(
                PaymentTransaction.builder().orderId("10").gateway("RAZORPAY").build(), "PAYMENT_FAILED");

        assertEquals("PAYMENT_COMPLETED", info.getStatus());
        verify(orders, never()).save(any());
    }
}
