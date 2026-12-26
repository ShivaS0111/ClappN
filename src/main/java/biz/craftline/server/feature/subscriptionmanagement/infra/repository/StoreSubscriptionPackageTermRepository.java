package biz.craftline.server.feature.subscriptionmanagement.infra.repository;

import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageTermEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StoreSubscriptionPackageTermRepository extends JpaRepository<StoreSubscriptionPackageTermEntity, Long> {
    Optional<StoreSubscriptionPackageTermEntity> findByPkg_IdAndTermMonths(Long packageId, Integer termMonths);
}
