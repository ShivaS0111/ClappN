package biz.craftline.server.feature.ordermanagement.domain.model;


import biz.craftline.server.feature.ordermanagement.api.dto.ReturnInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Domain model for OrderItem.
 * Represents a single item in an order.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderItem {
    /** Item ID */
    private Long id;
    /** Type of item: PRODUCT, VIRTUAL_PRODUCT, SERVICE */
    private Long itemType;
    /** Product ID (if applicable) */
    private Long itemIId;
    /** Quantity of the item */
    private int quantity;
    /** Subscription term in months when itemType is 5. */
    private Integer termMonths;
    /** Price of the item */
    private double price;

    // Item details & pricing
    private String itemName;
    private java.util.List<PackageContent> packageContents;
    private Double gstPercentage;
    private String gstMode;
    private Double gstAmount;
    private Double sgstPercentage;
    private Double cgstPercentage;
    private Double discountAmount;
    private String hsnSac;
    private String taxClassification;

    private java.math.BigDecimal billDiscountShare;
    private String discountType;
    private String manualDiscountType;
    private Double manualDiscountValue;

    /** Virtual product details (if applicable) */
    private VirtualProductDetails virtualProductDetails;
    /** Booking details (if applicable) */
    private BookingDetails bookingDetails;
    /** Delivery information for the item */
    private DeliveryInfo deliveryInfo;

    ReturnInfo returnInfo;
}