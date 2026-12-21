package biz.craftline.server.feature.businessstore.infra.repository;

import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface StoreRepository extends JpaRepository<StoreEntity, Long> {
    
    @Query("SELECT COUNT(s) > 0 FROM StoreEntity s WHERE s.id = :id AND s.status = :status AND s.business.status = 1")
    boolean existsByIdAndStatus(@Param("id") Long id, @Param("status") int status);

    // Hold the status stable until checkout commits, even under repeatable read.
    @Query(value = "SELECT s.status FROM store s JOIN business b ON b.id = s.business_id WHERE s.id = :id AND b.status = 1 LOCK IN SHARE MODE", nativeQuery = true)
    Integer lockSalesStatus(@Param("id") Long id);

    @Modifying
    @Transactional
    @Query("DELETE FROM StoreEntity s WHERE s.id = :id")
    void deleteStoreById(@Param("id") Long id);

    List<StoreEntity> searchStoreByStoreName(String keyword);

    @Query("SELECT s.id FROM StoreEntity s WHERE s.business.id = :businessId ORDER BY s.id")
    List<Long> findStoreIdsByBusiness(@Param("businessId") Long businessId);

    List<StoreEntity> findByBusinessId(long businessId);

    boolean existsByIdAndBusiness_Id(Long storeId, Long businessId);

    List<StoreEntity> findByBusinessIdIn(List<Long> businessIds);
}
