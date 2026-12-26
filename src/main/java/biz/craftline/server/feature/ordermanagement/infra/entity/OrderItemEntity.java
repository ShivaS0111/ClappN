package biz.craftline.server.feature.ordermanagement.infra.entity;

import biz.craftline.server.feature.ordermanagement.application.enums.OrderItemStatus;
import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "order_items")
public class OrderItemEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long itemType;// PRODUCT / SERVICE / VIRTUAL

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "term_months")
    private Integer termMonths;

    @Column(nullable = false)
    private double price;

    // Item details & pricing
    @Column(name = "item_name")
    private String itemName;
    @Column(name = "package_contents", columnDefinition = "TEXT")
    private String packageContents;
    @Column(name = "gst_percentage")
    private Double gstPercentage;
    private String gstMode;
    @Column(name = "gst_amount")
    private Double gstAmount;
    @Column(name = "sgst_percentage")
    private Double sgstPercentage;
    @Column(name = "cgst_percentage")
    private Double cgstPercentage;
    @Column(name = "discount_amount")
    private Double discountAmount;

    @jakarta.persistence.Column(name = "bill_discount_share", precision = 19, scale = 2)
    private java.math.BigDecimal billDiscountShare;
    @Column(name = "discount_type")
    private String discountType;
    @Column(name = "hsn_sac", length = 8)
    private String hsnSac;
    @Column(name = "tax_classification", length = 16)
    private String taxClassification;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderItemStatus status;
    // e.g. PENDING, PACKED, SHIPPED, DELIVERED, RETURNED, CANCELLED

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "delivery_info_id")
    private DeliveryInfoEntity deliveryInfo;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "return_info_id")
    private ReturnInfoEntity returnInfo;


    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "virtual_product_details_id")
    private VirtualProductDetailsEntity virtualProductDetails;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "booking_details_id")
    private BookingDetailsEntity bookingDetails;

    @ManyToOne
    @JoinColumn(name = "order_id")
    private OrderEntity order;

    // Getters and setters
    // ...
}

