package biz.craftline.server.feature.customermanagement.infra.repository;

import biz.craftline.server.feature.customermanagement.infra.entity.CustomerCreditEntryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerCreditEntryRepository extends JpaRepository<CustomerCreditEntryEntity, Long> {
    List<CustomerCreditEntryEntity> findByCustomerIdOrderByIdDesc(Long customerId);

    Optional<CustomerCreditEntryEntity> findFirstByOrderIdAndEntryTypeOrderByIdDesc(Long orderId, String entryType);
}
