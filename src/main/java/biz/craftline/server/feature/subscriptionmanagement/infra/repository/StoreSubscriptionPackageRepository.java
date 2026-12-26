package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StoreSubscriptionPackageRepository extends JpaRepository<StoreSubscriptionPackageEntity, Long> {
    List<StoreSubscriptionPackageEntity> findByStoreIdOrderByIdDesc(Long storeId);
}
