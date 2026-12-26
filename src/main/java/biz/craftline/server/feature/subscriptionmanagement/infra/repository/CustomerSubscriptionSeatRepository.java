package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerSubscriptionSeatRepository extends JpaRepository<CustomerSubscriptionSeatEntity, Long> {
    List<CustomerSubscriptionSeatEntity> findBySubscription_IdOrderBySeatNumberAsc(Long subscriptionId);

    Optional<CustomerSubscriptionSeatEntity> findByIdAndSubscription_Id(Long id, Long subscriptionId);

    List<CustomerSubscriptionSeatEntity> findByUserId(Long userId);

    List<CustomerSubscriptionSeatEntity> findByCustomerId(Long customerId);
}
