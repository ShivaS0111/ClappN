package biz.craftline.server.feature.membership.infra.repository;

import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MembershipRepository extends JpaRepository<MembershipEntity, Long> {

    Optional<MembershipEntity> findByUserIdAndBusinessId(Long userId, Long businessId);

    List<MembershipEntity> findByUserId(Long userId);

    List<MembershipEntity> findByUserIdAndStatus(Long userId, String status);

    List<MembershipEntity> findByBusinessId(Long businessId);

    @Query(value = """
            SELECT m.* FROM membership m
            JOIN membership_store_scope scope ON scope.membership_id=m.id
            JOIN store s ON s.id=scope.store_id AND s.business_id=m.business_id
            JOIN "user" u ON u.id=m.user_id
            WHERE s.id=:store AND m.status='ACTIVE' AND u.enabled AND u.account_non_locked
              AND u.account_non_expired AND u.credentials_non_expired
            """, nativeQuery = true)
    List<MembershipEntity> findBookableStaff(@Param("store") Long storeId);

    List<MembershipEntity> findByBusinessIdIn(Collection<Long> businessIds);

    @Query("SELECT DISTINCT m FROM MembershipEntity m JOIN m.storeScopes s WHERE s IN :storeIds")
    List<MembershipEntity> findByStoreScopeIn(@Param("storeIds") Collection<Long> storeIds);
}
