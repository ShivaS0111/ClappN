package biz.craftline.server.feature.businessstore.api.mapper;

import biz.craftline.server.feature.businessstore.api.dto.PackageItemDTO;
import biz.craftline.server.feature.businessstore.api.dto.StoreOfferedPackageDTO;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedPackage;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedService;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class StoreOfferedPackageDTOMapper {
    public static StoreOfferedPackageDTO toDTO(StoreOfferedPackage pkg) {
        StoreOfferedPackageDTO dto = new StoreOfferedPackageDTO();
        dto.setId(pkg.getId());
        dto.setStoreId(pkg.getStoreId());
        dto.setName(pkg.getName());
        dto.setDescription(pkg.getDescription());
        dto.setSearchNames(pkg.getSearchNames());
        dto.setPrice(pkg.getPrice());
        dto.setSuggestedPrice(pkg.getSuggestedPrice());
        dto.setPurchaseCost(pkg.getPurchaseCost());
        dto.setTotalMrp(pkg.getTotalMrp());
        dto.setTotalSellingPrice(pkg.getTotalSellingPrice());
        dto.setTotalDiscount(pkg.getTotalDiscount());
        dto.setDiscountPercent(pkg.getDiscountPercent());
        dto.setAvailable(pkg.getAvailable());
        dto.setStatus(pkg.getStatus());
        dto.setExpiresAt(pkg.getExpiresAt());
        dto.setPriceReviewRequired(pkg.getPriceReviewRequired());
        dto.setPriceNotice(pkg.getPriceNotice());
        dto.setShowAsProduct(pkg.getShowAsProduct());
        dto.setShowAsService(pkg.getShowAsService());
        dto.setShowAsPackage(pkg.getShowAsPackage());
        if (pkg.getProducts() != null) {
            dto.setProductIds(pkg.getProducts().stream().map(StoreOfferedProduct::getId).collect(Collectors.toSet()));
        }
        if (pkg.getServices() != null) {
            dto.setServiceIds(pkg.getServices().stream().map(StoreOfferedService::getId).collect(Collectors.toSet()));
        }
        if (pkg.getItems() != null) {
            dto.setItems(pkg.getItems().stream().map(StoreOfferedPackageDTOMapper::toItemDTO).toList());
        }
        return dto;
    }

    public static StoreOfferedPackage toModel(StoreOfferedPackageDTO dto, Set<StoreOfferedProduct> products, Set<StoreOfferedService> services) {
        StoreOfferedPackage pkg = new StoreOfferedPackage();
        pkg.setId(dto.getId());
        pkg.setStoreId(dto.getStoreId());
        pkg.setName(dto.getName());
        pkg.setDescription(dto.getDescription());
        pkg.setSearchNames(dto.getSearchNames());
        pkg.setPrice(dto.getPrice());
        pkg.setAvailable(dto.getAvailable());
        pkg.setStatus(dto.getStatus() != null ? dto.getStatus() : (Boolean.FALSE.equals(dto.getAvailable()) ? 0 : 1));
        pkg.setExpiresAt(dto.getExpiresAt());
        pkg.setShowAsProduct(dto.getShowAsProduct());
        pkg.setShowAsService(dto.getShowAsService());
        pkg.setShowAsPackage(dto.getShowAsPackage());
        pkg.setProducts(products);
        pkg.setServices(services);
        List<StoreOfferedPackage.PackageItem> items = new ArrayList<>();
        if (dto.getItems() != null && !dto.getItems().isEmpty()) {
            for (PackageItemDTO item : dto.getItems()) {
                items.add(toItem(item));
            }
        } else {
            if (products != null) {
                products.forEach(product -> items.add(legacyItem("PRODUCT", product.getId())));
            }
            if (services != null) {
                services.forEach(service -> items.add(legacyItem("SERVICE", service.getId())));
            }
        }
        pkg.setItems(items);
        return pkg;
    }

    private static PackageItemDTO toItemDTO(StoreOfferedPackage.PackageItem item) {
        PackageItemDTO dto = new PackageItemDTO();
        dto.setItemType(item.getItemType());
        dto.setItemId(item.getItemId());
        dto.setQuantity(item.getQuantity());
        dto.setName(item.getName());
        dto.setSellingPrice(item.getSellingPrice());
        dto.setMrp(item.getMrp());
        dto.setPurchaseCost(item.getPurchaseCost());
        dto.setDiscountPercent(item.getDiscountPercent());
        return dto;
    }

    private static StoreOfferedPackage.PackageItem toItem(PackageItemDTO dto) {
        StoreOfferedPackage.PackageItem item = new StoreOfferedPackage.PackageItem();
        item.setItemType(dto.getItemType());
        item.setItemId(dto.getItemId());
        item.setQuantity(dto.getQuantity() == null || dto.getQuantity() < 1 ? 1 : dto.getQuantity());
        return item;
    }

    private static StoreOfferedPackage.PackageItem legacyItem(String type, Long id) {
        StoreOfferedPackage.PackageItem item = new StoreOfferedPackage.PackageItem();
        item.setItemType(type);
        item.setItemId(id);
        item.setQuantity(1);
        return item;
    }
}
