package biz.craftline.server.feature.invoicemanagement.domain.model;

import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;


import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Invoice {
    private Long id;
    private Long orderId;
    private Long storeId;
    private String currencyCode;

    private BillingCustomer billingCustomer;
    private BigDecimal totalAmount;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal gstAmount;
    private BigDecimal gstExtra;
    private String sellerName;
    private String sellerGstin;
    private String sellerAddress;
    private String sellerStateCode;
    private String sellerTaxpayerType;
    private String placeOfSupplyState;
    private String supplyType;
    private String invoiceKind;
    private BigDecimal taxableValue;
    private BigDecimal tcsAmount;
    private BigDecimal sellerSettlement;
    private LocalDateTime invoiceDate;
    private InvoiceStatus status;
    private List<InvoiceItem> items;
}
