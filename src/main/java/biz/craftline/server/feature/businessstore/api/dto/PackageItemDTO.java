package biz.craftline.server.feature.businessstore.api.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PackageItemDTO {
    private String itemType;
    private Long itemId;
    private Integer quantity;
    private String name;
    private Double sellingPrice;
    private Double mrp;
    private Double purchaseCost;
    private Double discountPercent;
}
