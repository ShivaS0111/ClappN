package biz.craftline.server.feature.businessstore.domain.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Setter
@Getter
public class StoreOfferedPackage {

    private Long id;
    private String name;
    private String description;
    private List<String> searchNames;
    private Long storeId;
    private Integer status;
    private Set<StoreOfferedProduct> products;
    private Set<StoreOfferedService> services;
    private List<PackageItem> items = new ArrayList<>();
    private Double price;
    private Double suggestedPrice;
    private Double purchaseCost;
    private Double totalMrp;
    private Double totalSellingPrice;
    private Double totalDiscount;
    private Double discountPercent;
    private Boolean available;
    private LocalDate expiresAt;
    private Boolean priceReviewRequired;
    private String priceNotice;
    private Boolean showAsProduct;
    private Boolean showAsService;
    private Boolean showAsPackage;

    @Getter
    @Setter
    public static class PackageItem {
        private String itemType;
        private Long itemId;
        private Integer quantity;
        private String name;
        private Double sellingPrice;
        private Double mrp;
        private Double purchaseCost;
        private Double discountPercent;
    }
}
