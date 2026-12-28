package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerSubscriptionRepository extends JpaRepository<CustomerSubscriptionEntity, Long> {
    List<CustomerSubscriptionEntity> findByStoreIdOrderByIdDesc(Long storeId);

    List<CustomerSubscriptionEntity> findByBuyerCustomerId(Long buyerCustomerId);
}
