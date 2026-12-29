package biz.craftline.server.feature.businessstore.api.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Setter
@Getter
public class StoreOfferedPackageDTO {
    private Long id;
    private Long storeId;
    private String name;
    private String description;
    private List<String> searchNames;
    private Set<Long> productIds;
    private Set<Long> serviceIds;
    private List<PackageItemDTO> items;
    private Double price;
    private Double suggestedPrice;
    private Double purchaseCost;
    private Double totalMrp;
    private Double totalSellingPrice;
    private Double totalDiscount;
    private Double discountPercent;
    private Boolean available;
    private Integer status;
    private LocalDate expiresAt;
    private Boolean priceReviewRequired;
    private String priceNotice;
    private Boolean showAsProduct;
    private Boolean showAsService;
    private Boolean showAsPackage;
}
