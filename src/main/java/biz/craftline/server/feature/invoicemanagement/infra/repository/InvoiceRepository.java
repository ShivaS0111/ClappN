package biz.craftline.server.feature.invoicemanagement.infra.repository;


import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface InvoiceRepository extends JpaRepository<InvoiceEntity, Long> {
    List<InvoiceEntity> findByOrderIdOrderByIdDesc(Long orderId);
    List<InvoiceEntity> findByOrderIdInOrderByIdDesc(java.util.Collection<Long> orderIds);
    List<InvoiceEntity> findByStoreId(Long storeId);
    List<InvoiceEntity> findByStoreIdIn(List<Long> storeIds);
}
