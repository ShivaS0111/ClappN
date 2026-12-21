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

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItemEntity> items;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "delivery_info_id")
    private DeliveryInfoEntity deliveryInfo;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "payment_info_id")
    private PaymentInfoEntity paymentInfo;

}

