package biz.craftline.server.feature.invoicemanagement.infra.mapper;

import biz.craftline.server.config.security.SecurityContextService;


import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.model.InvoiceItem;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceItemEntity;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.stream.Collectors;

@Component
@lombok.RequiredArgsConstructor
public class InvoiceEntityMapper {
    private final SecurityContextService security;

    public InvoiceEntity toEntity(Invoice invoice) {
        if (invoice == null) return null;
        return InvoiceEntity.builder()
                .orderId(invoice.getOrderId())
                .storeId(invoice.getStoreId())
                .currencyCode(invoice.getCurrencyCode())
                .totalAmount(invoice.getTotalAmount())
                .subtotal(invoice.getSubtotal())
                .discountAmount(invoice.getDiscountAmount())
                .gstAmount(invoice.getGstAmount())
                .gstExtra(invoice.getGstExtra())
                .sellerName(invoice.getSellerName())
                .sellerGstin(invoice.getSellerGstin())
                .sellerAddress(invoice.getSellerAddress())
                .sellerStateCode(invoice.getSellerStateCode())
                .sellerTaxpayerType(invoice.getSellerTaxpayerType())
                .placeOfSupplyState(invoice.getPlaceOfSupplyState())
                .supplyType(invoice.getSupplyType())
                .invoiceKind(invoice.getInvoiceKind())
                .taxableValue(invoice.getTaxableValue())
                .tcsAmount(invoice.getTcsAmount())
                .sellerSettlement(invoice.getSellerSettlement())
                .status(invoice.getStatus())
                .build();
    }

    public InvoiceItemEntity toItemEntity(InvoiceItem item) {
        if (item == null) return null;
        return InvoiceItemEntity.builder()
                .productId(item.getProductId())
                .itemType(item.getItemType())
                .itemName(item.getItemName())
                .packageContents(biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson.write(item.getPackageContents()))
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                        .gstMode(item.getGstMode())
                        .gstRate(item.getGstRate())
                .cgstRate(item.getCgstRate())
                .sgstRate(item.getSgstRate())
                        .gstAmount(item.getGstAmount())
                        .discountAmount(item.getDiscountAmount())
                        .hsnSac(item.getHsnSac())
                        .billDiscountShare(item.getBillDiscountShare())
                .build();
    }

    public Invoice toDomain(InvoiceEntity e, List<InvoiceItemEntity> items) {
        if (e == null) return null;
        return Invoice.builder()
                .id(e.getId())
                .orderId(e.getOrderId())
                .billingCustomer(e.getBillingCustomer() == null ? null : e.getBillingCustomer().visibleTo(security.hasPermission("customer.read")))
                .storeId(e.getStoreId())
                .currencyCode(e.getCurrencyCode())
                .totalAmount(e.getTotalAmount())
                .subtotal(e.getSubtotal())
                .discountAmount(e.getDiscountAmount())
                .gstAmount(e.getGstAmount())
                .gstExtra(e.getGstExtra())
                .sellerName(e.getSellerName())
                .sellerGstin(e.getSellerGstin())
                .sellerAddress(e.getSellerAddress())
                .sellerStateCode(e.getSellerStateCode())
                .sellerTaxpayerType(e.getSellerTaxpayerType())
                .placeOfSupplyState(e.getPlaceOfSupplyState())
                .supplyType(e.getSupplyType())
                .invoiceKind(e.getInvoiceKind())
                .taxableValue(e.getTaxableValue())
                .tcsAmount(e.getTcsAmount())
                .sellerSettlement(e.getSellerSettlement())
                .invoiceDate(e.getInvoiceDate())
                .status(e.getStatus())
                .items(items.stream().map(it -> InvoiceItem.builder()
                        .productId(it.getProductId())
                        .itemType(it.getItemType())
                        .itemName(it.getItemName())
                        .packageContents(biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson.read(it.getPackageContents()))
                        .quantity(it.getQuantity())
                        .unitPrice(it.getUnitPrice())
                        .gstMode(it.getGstMode())
                        .gstRate(it.getGstRate())
                        .cgstRate(it.getCgstRate())
                        .sgstRate(it.getSgstRate())
                        .gstAmount(it.getGstAmount())
                        .discountAmount(it.getDiscountAmount())
                        .hsnSac(it.getHsnSac())
                        .billDiscountShare(it.getBillDiscountShare())
                        .build()).collect(Collectors.toList()))
                .build();
    }
}
