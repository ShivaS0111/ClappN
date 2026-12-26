package biz.craftline.server.feature.ordermanagement.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Data Transfer Object for OrderItem.
 * Represents a single item in an order for API communication.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OrderItemDTO {
    /** Item ID */
    private Long id;
    /** Type of item: PRODUCT, VIRTUAL_PRODUCT, SERVICE */
    private Long itemType;
    /** Item ID (if applicable) */
    private Long itemId;
    /** Quantity of the item */
    private int quantity;
    private Integer termMonths;
    /**
     * Unit price — ignored on place-order (server resolves from store/business catalog).
     * Populated on responses.
     */
    private Double price;

    // Item details & pricing
    private String itemName;
    private java.util.List<biz.craftline.server.feature.ordermanagement.domain.model.PackageContent> packageContents;
    private Double gstPercentage;
    private String gstMode;
    private Double gstAmount;
    private Double sgstPercentage;
    private Double cgstPercentage;
    private Double discountAmount;

    private java.math.BigDecimal billDiscountShare;
    private String discountType;
    private String manualDiscountType;
    private Double manualDiscountValue;

    /** Virtual product details (if applicable) */
    private VirtualProductDetailsDTO virtualProductDetails;
    /** Booking details (if applicable) */
    private BookingDetailsDTO bookingDetails;
    /** Delivery information for the item */
    private DeliveryInfoDTO deliveryInfo;

    //ReturnInfoDTO returnInfo;
}
