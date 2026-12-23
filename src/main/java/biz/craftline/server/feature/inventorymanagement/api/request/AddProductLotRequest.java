package biz.craftline.server.feature.inventorymanagement.api.request;

import lombok.Data;

@Data
public class AddProductLotRequest {

    private Long productId;

    private Long storeId;

    private String lotCode;

    private int quantity;     // Total initially purchased

    private int blocked;      // Temporarily reserved

    private int sold;         // Permanently sold

    private double unitPrice;
    private Double sellingPrice;
    private Double mrp;

    private Long currency;

    private Long country;

    private int active;

    private String purchasedAt;

    private String mfgDate;

    private String expiryAt;
}
