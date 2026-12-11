package biz.craftline.server.feature.invoicemanagement.application.service;


import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.service.InvoiceDomainService;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderStatus;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvoiceServiceImpl implements InvoiceDomainService {

    private final biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceRepository invoiceRepository;
    private final biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceItemRepository invoiceItemRepository;
    private final biz.craftline.server.feature.invoicemanagement.infra.mapper.InvoiceEntityMapper mapper;
    private final SecurityContextService securityContextService;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final InvoicePdfService invoicePdfService;
    private final StoreRepository storeRepository;
    private final BusinessActionAuthorization businessAuthorization;

    @Override
    @Transactional
    public Invoice generate(Long orderId, Long storeId) {
        if (orderId == null) {
            throw new IllegalArgumentException("orderId is required");
        }
        if (storeId == null) {
            throw new IllegalArgumentException("storeId is required");
        }
        securityContextService.validateStoreAccess(storeId);

        OrderEntity order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
        securityContextService.validateStoreAccess(order.getStoreId());
        if (!storeId.equals(order.getStoreId())) {
            throw new AccessDeniedException("Order does not belong to store: " + storeId);
        }
        Long businessId = storeRepository.findById(storeId)
                .map(StoreEntity::getBusiness)
                .map(business -> business.getId())
                .orElseThrow(() -> new IllegalStateException("Invoice generation requires a store with an owning business"));
        businessAuthorization.require(businessId, "invoice.create");

        // Idempotent: return existing non-void invoice for the order
        Optional<InvoiceEntity> existing = findActiveInvoice(invoiceRepository.findByOrderIdOrderByIdDesc(orderId));
        if (existing.isPresent()) {
            InvoiceEntity invoice = existing.get();
            securityContextService.validateStoreAccess(invoice.getStoreId());
            if (!storeId.equals(invoice.getStoreId())) {
                throw new AccessDeniedException("Invoice does not belong to store: " + storeId);
            }
            return mapper.toDomain(invoice, invoiceItemRepository.findByInvoiceId(invoice.getId()));
        }
        if (!OrderStatus.COMPLETED.name().equals(order.getStatus())) {
            throw new IllegalStateException("Complete the order before generating an invoice");
        }
        if (order.getPaymentInfo() == null || !order.getPaymentInfo().isPaidInFull(order.getTotalAmount())) {
            throw new IllegalStateException("Record the full payment before generating an invoice");
        }

        InvoiceEntity entity = InvoiceEntity.builder()
                .orderId(orderId)
                .storeId(storeId)
                .totalAmount(order.getTotalAmount())
                .status(InvoiceStatus.GENERATED)
                .build();

        InvoiceEntity saved = invoiceRepository.save(entity);

        List<OrderItemEntity> orderItems = orderItemRepository.findByOrder_Id(orderId);
        for (OrderItemEntity oi : orderItems) {
            invoiceItemRepository.save(InvoiceItemEntity.builder()
                    .invoiceId(saved.getId())
                    .productId(oi.getItemId() != null ? oi.getItemId() : 0L)
                    .quantity(oi.getQuantity())
                    .unitPrice(BigDecimal.valueOf(oi.getPrice()))
                    .build());
        }

        return mapper.toDomain(saved, invoiceItemRepository.findByInvoiceId(saved.getId()));
    }

    @Override
    public Optional<Invoice> findByOrderId(Long orderId) {
        List<InvoiceEntity> invoices = invoiceRepository.findByOrderIdOrderByIdDesc(orderId);
        return findActiveInvoice(invoices).or(() -> invoices.stream().findFirst()).map(e -> {
            securityContextService.validateStoreAccess(e.getStoreId());
            return mapper.toDomain(e, invoiceItemRepository.findByInvoiceId(e.getId()));
        });
    }

    private Optional<InvoiceEntity> findActiveInvoice(List<InvoiceEntity> invoices) {
        return invoices.stream()
                .filter(invoice -> invoice.getStatus() != InvoiceStatus.VOID && invoice.getStatus() != InvoiceStatus.CANCELLED)
                .findFirst();
    }

    @Override
    @Transactional
    public Invoice voidInvoice(Long invoiceId) {
        InvoiceEntity entity = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceId));
        securityContextService.validateStoreAccess(entity.getStoreId());
        if (entity.getStatus() == InvoiceStatus.VOID) {
            return mapper.toDomain(entity, invoiceItemRepository.findByInvoiceId(entity.getId()));
        }
        if (entity.getStatus() == InvoiceStatus.PAID) {
            throw new IllegalStateException("Cannot void a paid invoice");
        }
        entity.setStatus(InvoiceStatus.VOID);
        InvoiceEntity saved = invoiceRepository.save(entity);
        return mapper.toDomain(saved, invoiceItemRepository.findByInvoiceId(saved.getId()));
    }

    public Invoice getById(Long id) {
        InvoiceEntity entity = invoiceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        return mapper.toDomain(entity, invoiceItemRepository.findByInvoiceId(entity.getId()));
    }

    public byte[] generatePdfBytes(Long id) {
        return invoicePdfService.generatePdf(getById(id));
    }
}
