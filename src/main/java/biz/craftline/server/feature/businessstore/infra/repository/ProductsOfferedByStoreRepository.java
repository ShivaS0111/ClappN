package biz.craftline.server.feature.businessstore.infra.repository;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductsOfferedByStoreRepository extends JpaRepository<StoreOfferedProductEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM StoreOfferedProductEntity p WHERE p.id = :id")
    Optional<StoreOfferedProductEntity> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM StoreOfferedProductEntity p WHERE p.storeId = :storeId AND p.businessProductId = :productId")
    Optional<StoreOfferedProductEntity> findByStoreAndProductForUpdate(@Param("storeId") Long storeId, @Param("productId") Long productId);

    void deleteStoreProductById(Long id);

    boolean existsByStoreIdAndBusinessProductId(Long storeId, Long businessProductId);

    Optional<StoreOfferedProductEntity> findByStoreIdAndBusinessProductId(Long storeId, Long businessProductId);

    void deleteByStoreIdAndBusinessProductId(Long storeId, Long businessProductId);

    Optional<List<StoreOfferedProductEntity>> findProductsByStoreId(Long id);

    Optional<List<StoreOfferedProductEntity>> findByBusinessId(Long id);

    @Query("SELECT bs FROM StoreOfferedProductEntity bs WHERE  (LOWER(bs.aliasName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(bs.description) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    List<StoreOfferedProductEntity> searchByKeyword(@Param("keyword") String keyword);

    @Query("""
    SELECT bs
    FROM StoreOfferedProductEntity bs
    WHERE bs.storeId = :storeId
      AND (
           LOWER(bs.aliasName) LIKE LOWER(CONCAT('%', :keyword, '%'))
        OR LOWER(bs.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
      )
    """)
    List<StoreOfferedProductEntity> searchByStoreIdAndKeyword(
            @Param("storeId") String storeId,
            @Param("keyword") String keyword
    );

    @Query("""
                SELECT p
                FROM StoreOfferedProductEntity p
                WHERE p.storeId IN :storeIds
                  AND p.status = 1
            """)
    List<StoreOfferedProductEntity>  findProductsByStoreIdInList(@Param("storeIds") List<Long> storeIds);
}
