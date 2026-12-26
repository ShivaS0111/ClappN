package biz.craftline.server.feature.invoicemanagement.infra.entity;

import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;


import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "invoice")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "store_id", nullable = false)
    private Long storeId;
    @Column(name = "currency_code", length = 3, nullable = false, updatable = false)
    private String currencyCode;

    @Embedded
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

    @CreationTimestamp
    private LocalDateTime invoiceDate;

    @Enumerated(EnumType.STRING)
    private InvoiceStatus status;
}
