package biz.craftline.server.feature.ordermanagement.infra.entity;

import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;

import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Entity
@Table(name = "orders")
public class OrderEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id")
    private Long storeId;
    @Column(name = "currency_code", length = 3, nullable = false, updatable = false)
    private String currencyCode;

    @Embedded
    private BillingCustomer billingCustomer;

    @Column(nullable = true)
    private Long customerId;

    @Column(nullable = false)
    private BigDecimal totalAmount;

    @Column(nullable = false)
    private LocalDateTime orderDate;

    @Column(nullable = false)
    private String status;

    // Pricing breakdown
    @Column
    private BigDecimal subtotal;
    @Column(name = "total_gst")
    private BigDecimal totalGst;
    @Column(name = "total_discount")
    private BigDecimal totalDiscount;
    @Column(name = "bill_discount")
    private BigDecimal billDiscount;
    @Column(name = "bill_discount_type")
    private String billDiscountType;
    @Column(name = "coupon_code")
    private String couponCode;
    @Column(columnDefinition = "TEXT")
    private String notes;
    @Column(name = "prescription_id", length = 80)
    private String prescriptionId;
    @Column(name = "prescription_file_url", length = 255)
    private String prescriptionFileUrl;

    @Column(name = "customer_pickup", nullable = false, updatable = false)
    private boolean customerPickup;
    @Column(name = "customer_delivery", nullable = false, updatable = false)
    private boolean customerDelivery;
    @Column(name = "delivery_fee", nullable = false)
    private BigDecimal deliveryFee = BigDecimal.ZERO;
    private LocalDateTime cashRefundedAt;
    private Long cashRefundedBy;
    private Long cashRefundedMinor;

    @Column(name = "seller_gstin", length = 15)
    private String sellerGstin;
    @Column(name = "seller_taxpayer_type", length = 20)
    private String sellerTaxpayerType;
    @Column(name = "seller_state_code", length = 2)
    private String sellerStateCode;
    @Column(name = "place_of_supply_state", length = 2)
    private String placeOfSupplyState;
    @Column(name = "supply_type", length = 8)
    private String supplyType;
    @Column(name = "invoice_kind", length = 20)
    private String invoiceKind;
    @Column(name = "taxable_value")
    private BigDecimal taxableValue;
    @Column(name = "tcs_amount")
    private BigDecimal tcsAmount;
    @Column(name = "tcs_cgst")
    private BigDecimal tcsCgst;
    @Column(name = "tcs_sgst")
    private BigDecimal tcsSgst;
    @Column(name = "tcs_igst")
    private BigDecimal tcsIgst;
    @Column(name = "seller_settlement")
    private BigDecimal sellerSettlement;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItemEntity> items;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "delivery_info_id")
    private DeliveryInfoEntity deliveryInfo;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "payment_info_id")
    private PaymentInfoEntity paymentInfo;

}

