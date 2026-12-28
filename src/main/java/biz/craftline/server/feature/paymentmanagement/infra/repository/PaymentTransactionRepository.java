package biz.craftline.server.feature.paymentmanagement.infra.repository;

import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByProviderPaymentId(String providerPaymentId);

    Optional<PaymentTransaction> findByProviderOrderId(String providerOrderId);

    List<PaymentTransaction> findByOrderId(String orderId);

    List<PaymentTransaction> findByOrderIdInOrderByIdDesc(java.util.Collection<String> orderIds);
}
