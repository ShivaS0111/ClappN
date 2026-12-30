package biz.craftline.server.feature.customermanagement.infra.repository;

import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * JPA Repository for Customer entities.
 */
@Repository
public interface CustomerRepository extends JpaRepository<CustomerEntity, Long> {
    
    List<CustomerEntity> findByStoreId(Long storeId);

    @Query("""
            select c from CustomerEntity c
            where c.storeId = :storeId and c.status in (1, 2)
              and (locate(:name, lower(concat(c.firstName, ' ', coalesce(c.lastName, '')))) > 0
                or (:phone <> '' and locate(:phone, cast(regexp_replace(coalesce(c.phone, ''), '[^0-9]', '') as String)) > 0))
            order by c.firstName, c.lastName, c.id
            """)
    List<CustomerEntity> searchForCheckout(@Param("storeId") Long storeId, @Param("name") String name,
                                           @Param("phone") String phone, Pageable page);
    
    List<CustomerEntity> findByBusinessId(Long businessId);
    
    Optional<CustomerEntity> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CustomerEntity c where c.id = :id")
    Optional<CustomerEntity> findByIdForUpdate(@Param("id") Long id);
    
    List<CustomerEntity> findByStatus(int status);
    
    List<CustomerEntity> findByStoreIdAndStatus(Long storeId, int status);

    List<CustomerEntity> findByStoreIdIn(List<Long> storeIds);

    List<CustomerEntity> findByBusinessIdIn(List<Long> businessIds);

    List<CustomerEntity> findByUserId(Long userId);
}
