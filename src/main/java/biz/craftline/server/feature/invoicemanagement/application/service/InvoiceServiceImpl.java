package biz.craftline.server.feature.invoicemanagement.application.service;

import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;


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
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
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
        return generateAuthorized(orderId, storeId, order);
    }

    @Override
    @Transactional
    public Invoice generateForBooking(Long orderId, Long storeId) {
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
        businessAuthorization.requireAny(businessId, "booking.update", "invoice.create");
        return generateAuthorized(orderId, storeId, order);
    }

    private Invoice generateAuthorized(Long orderId, Long storeId, OrderEntity order) {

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
        if (!LifecycleStatuses.isSettledSale(order.getStatus(), order.isCustomerPickup())) {
            throw new IllegalStateException("Complete the order before generating an invoice");
        }
        if (order.getPaymentInfo() == null || !order.getPaymentInfo().isPaidInFull(order.getTotalAmount())) {
            throw new IllegalStateException("Record the full payment before generating an invoice");
        }

        List<OrderItemEntity> orderItems = orderItemRepository.findByOrder_Id(orderId);
        boolean hasGst = orderItems.stream().anyMatch(item -> item.getGstMode() != null);
        BigDecimal gstExtra = hasGst ? orderItems.stream().filter(item -> "EXTRA".equals(item.getGstMode()))
                .map(item -> decimal(item.getGstAmount())).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add) : null;
        var store = storeRepository.findById(storeId).orElse(null);
        var business = store == null ? null : store.getBusiness();
        InvoiceEntity entity = InvoiceEntity.builder()
                .orderId(orderId)
                .billingCustomer(order.getBillingCustomer() != null ? order.getBillingCustomer() : BillingCustomer.legacy(order.getCustomerId()))
                .storeId(storeId)
                .currencyCode(order.getCurrencyCode() == null ? "INR" : order.getCurrencyCode())
                .totalAmount(order.getTotalAmount())
                .subtotal(order.getSubtotal())
                .discountAmount(order.getTotalDiscount())
                .gstAmount(hasGst ? order.getTotalGst() : null)
                .gstExtra(gstExtra)
                .sellerName(business == null ? null : business.getBusinessName())
                .sellerGstin(order.getSellerGstin() != null ? order.getSellerGstin() : (business == null ? null : business.getGstin()))
                .sellerAddress(store == null ? null : store.getAddress())
                .sellerStateCode(order.getSellerStateCode())
                .sellerTaxpayerType(order.getSellerTaxpayerType())
                .placeOfSupplyState(order.getPlaceOfSupplyState())
                .supplyType(order.getSupplyType())
                .invoiceKind(order.getInvoiceKind())
                .taxableValue(order.getTaxableValue())
                .tcsAmount(order.getTcsAmount())
                .sellerSettlement(order.getSellerSettlement())
                .status(InvoiceStatus.GENERATED)
                .build();

        InvoiceEntity saved = invoiceRepository.save(entity);

        for (OrderItemEntity oi : orderItems) {
            invoiceItemRepository.save(InvoiceItemEntity.builder()
                    .invoiceId(saved.getId())
                    .productId(oi.getItemId() != null ? oi.getItemId() : 0L)
                    .itemType(oi.getItemType())
                    .itemName(oi.getItemName())
                    .packageContents(oi.getPackageContents())
                    .quantity(oi.getQuantity())
                    .unitPrice(BigDecimal.valueOf(oi.getPrice()))
                    .gstMode(oi.getGstMode())
                    .gstRate(oi.getGstMode() == null ? null : decimal(oi.getGstPercentage()))
                    .cgstRate(oi.getGstMode() == null ? null : decimal(oi.getCgstPercentage()))
                    .sgstRate(oi.getGstMode() == null ? null : decimal(oi.getSgstPercentage()))
                    .gstAmount(oi.getGstMode() == null ? null : decimal(oi.getGstAmount()))
                    .discountAmount(decimal(oi.getDiscountAmount()))
                    .hsnSac(oi.getHsnSac())
                    .billDiscountShare(oi.getBillDiscountShare())
                    .build());
        }
        if (order.getDeliveryFee() != null && order.getDeliveryFee().signum() > 0) {
            invoiceItemRepository.save(InvoiceItemEntity.builder()
                    .invoiceId(saved.getId())
                    .productId(0L)
                    .itemName("Delivery fee")
                    .quantity(1)
                    .unitPrice(order.getDeliveryFee())
                    .gstMode("NONE")
                    .gstRate(BigDecimal.ZERO)
                    .gstAmount(BigDecimal.ZERO)
                    .discountAmount(BigDecimal.ZERO)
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

    private static BigDecimal decimal(Double amount) {
        return amount == null ? null : BigDecimal.valueOf(amount);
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
