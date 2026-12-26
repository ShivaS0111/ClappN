package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerSubscriptionEntitlementRepository extends JpaRepository<CustomerSubscriptionEntitlementEntity, Long> {
    List<CustomerSubscriptionEntitlementEntity> findBySubscription_Id(Long subscriptionId);

    Optional<CustomerSubscriptionEntitlementEntity> findBySubscription_IdAndStoreServiceId(Long subscriptionId, Long storeServiceId);
}
