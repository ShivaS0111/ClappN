package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionVisitEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerSubscriptionVisitRepository extends JpaRepository<CustomerSubscriptionVisitEntity, Long> {
    List<CustomerSubscriptionVisitEntity> findBySubscriptionId(Long subscriptionId);

    List<CustomerSubscriptionVisitEntity> findByBookingId(Long bookingId);

    List<CustomerSubscriptionVisitEntity> findBySubscriptionIdAndStoreServiceIdAndStatus(Long subscriptionId, Long storeServiceId, String status);
}
