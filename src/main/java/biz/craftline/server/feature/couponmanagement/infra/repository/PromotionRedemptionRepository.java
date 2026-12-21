package biz.craftline.server.feature.couponmanagement.infra.repository;

import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionRedemptionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;

public interface PromotionRedemptionRepository extends JpaRepository<PromotionRedemptionEntity, Long> {

    long countByPromotionIdAndUserIdAndReversedAtIsNull(Long promotionId, Long userId);

    List<PromotionRedemptionEntity> findByOrderIdAndReversedAtIsNull(Long orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<PromotionRedemptionEntity> findByPromotionIdAndUserIdAndReversedAtIsNull(Long promotionId, Long userId);
}
