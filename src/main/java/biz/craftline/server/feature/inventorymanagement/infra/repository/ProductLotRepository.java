package biz.craftline.server.feature.inventorymanagement.infra.repository;

import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductLotRepository extends JpaRepository<ProductLotEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT lot FROM product_lot lot WHERE lot.id = :id")
    Optional<ProductLotEntity> findByIdForUpdate(@Param("id") Long id);

    List<ProductLotEntity> findByProductId(Long productId);
    boolean existsByProductId(Long productId);
    List<ProductLotEntity> findByStoreIdAndProductId(Long storeId, Long productId);

    List<ProductLotEntity> findByStoreId(Long storeId);

    /** active is an int flag (1 = active), not boolean */
    List<ProductLotEntity> findByActive(int active);

    List<ProductLotEntity> findByProductIdAndActive(Long productId, int active);

    List<ProductLotEntity> findByStoreIdAndProductIdAndActive(Long storeId, Long productId, int active);

    String AVAILABLE_FEFO_QUERY = """
            SELECT lot FROM product_lot lot
            WHERE lot.storeId = :storeId AND lot.productId = :offeringId AND lot.active = 1
              AND lot.quantity > lot.blocked + lot.sold
            ORDER BY CASE WHEN lot.expiryAt IS NULL THEN 1 ELSE 0 END, lot.expiryAt, lot.id
            """;

    @Query(AVAILABLE_FEFO_QUERY)
    List<ProductLotEntity> findAvailableLotsInFefoOrder(@Param("storeId") Long storeId,
                                                      @Param("offeringId") Long offeringId,
                                                      Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(AVAILABLE_FEFO_QUERY)
    List<ProductLotEntity> findAvailableLotsInFefoOrderForUpdate(@Param("storeId") Long storeId,
                                                               @Param("offeringId") Long offeringId,
                                                               Pageable pageable);
    List<ProductLotEntity> findByStoreIdIn(List<Long> storeIds);

    List<ProductLotEntity> findByStoreIdInAndActive(List<Long> storeIds, int active);
}
