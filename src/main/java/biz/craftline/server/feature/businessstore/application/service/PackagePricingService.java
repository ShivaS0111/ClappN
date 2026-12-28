package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedPackage;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageItemEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PackagePricingService {

    private final ProductsOfferedByStoreRepository products;
    private final ServicesOfferedByStoreRepository services;
    private final ProductLotRepository lots;
    private final ProductSellingPriceResolver productPrices;
    private final StoreItemPriceHandleRepository prices;
    private final BusinessProductJpaRepository businessProducts;
    private final BusinessServicesJpaRepository businessServices;
    private final StoreOfferedPackageRepository packages;

    public List<biz.craftline.server.feature.ordermanagement.domain.model.PackageContent> snapshotContents(
            StoreOfferedPackageEntity entity) {
        List<biz.craftline.server.feature.ordermanagement.domain.model.PackageContent> contents = new ArrayList<>();
        if (entity.getItems() == null) {
            return contents;
        }
        for (StoreOfferedPackageItemEntity item : entity.getItems()) {
            StoreOfferedPackage.PackageItem line = priceItem(entity.getStoreId(), item);
            contents.add(biz.craftline.server.feature.ordermanagement.domain.model.PackageContent.builder()
                    .itemType(line.getItemType())
                    .itemId(line.getItemId())
                    .name(line.getName())
                    .quantity(line.getQuantity())
                    .unitPrice(value(line.getSellingPrice()))
                    .build());
        }
        return contents;
    }

    public List<biz.craftline.server.feature.ordermanagement.domain.model.PackageContent> currentContents(
            Long storeId, Long packageId) {
        if (storeId == null || packageId == null) return List.of();
        return packages.findById(packageId)
                .filter(pkg -> Objects.equals(storeId, pkg.getStoreId()))
                .map(this::snapshotContents)
                .orElse(List.of());
    }

    public double currentSellingPrice(Long storeId, String itemType, Long itemId) {
        if (storeId == null || itemId == null) return 0d;
        StoreOfferedPackageItemEntity item = StoreOfferedPackageItemEntity.builder()
                .itemType(itemType).itemId(itemId).quantity(1).build();
        return value(priceItem(storeId, item).getSellingPrice());
    }

    public void applyLivePrices(StoreOfferedPackageEntity entity, StoreOfferedPackage domain) {
        double purchase = 0;
        double mrp = 0;
        double selling = 0;
        List<StoreOfferedPackage.PackageItem> lines = new ArrayList<>();
        if (entity.getItems() != null) {
            for (StoreOfferedPackageItemEntity item : entity.getItems()) {
                StoreOfferedPackage.PackageItem line = priceItem(entity.getStoreId(), item);
                lines.add(line);
                int quantity = line.getQuantity() == null ? 1 : line.getQuantity();
                purchase += value(line.getPurchaseCost()) * quantity;
                mrp += value(line.getMrp()) * quantity;
                selling += value(line.getSellingPrice()) * quantity;
            }
        }
        domain.setItems(lines);
        domain.setPurchaseCost(round(purchase));
        domain.setTotalMrp(round(mrp));
        domain.setTotalSellingPrice(round(selling));
        domain.setSuggestedPrice(round(selling));
        double packagePrice = domain.getPrice() != null ? domain.getPrice() : selling;
        domain.setTotalDiscount(round(Math.max(0, mrp - packagePrice)));
        domain.setDiscountPercent(mrp > 0 ? round(((mrp - packagePrice) / mrp) * 100) : 0);
        entity.setPurchaseCost(domain.getPurchaseCost());
        entity.setTotalMrp(domain.getTotalMrp());
        entity.setTotalSellingPrice(domain.getTotalSellingPrice());
        entity.setSuggestedPrice(domain.getSuggestedPrice());
    }

    @Transactional
    public void refreshProduct(Long storeId, Long offeringId) {
        refreshMatching(storeId, "PRODUCT", offeringId);
    }

    @Transactional
    public void refreshService(Long storeId, Long offeringId) {
        refreshMatching(storeId, "SERVICE", offeringId);
    }

    @Transactional
    public void refreshLot(Long lotId) {
        lots.findById(lotId).ifPresent(lot -> refreshProduct(lot.getStoreId(), lot.getProductId()));
    }

    private void refreshMatching(Long storeId, String itemType, Long itemId) {
        if (storeId == null || itemId == null) return;
        for (StoreOfferedPackageEntity pkg : packages.findByStoreId(storeId)) {
            boolean matches = pkg.getItems() != null && pkg.getItems().stream()
                    .anyMatch(item -> itemType.equals(item.getItemType()) && itemId.equals(item.getItemId()));
            if (matches) {
                refreshPackage(pkg);
            }
        }
    }

    @Transactional
    public void refreshPackage(StoreOfferedPackageEntity pkg) {
        Double previousSuggested = pkg.getSuggestedPrice();
        Double previousPrice = pkg.getPrice();
        StoreOfferedPackage domain = new StoreOfferedPackage();
        domain.setPrice(pkg.getPrice());
        applyLivePrices(pkg, domain);
        boolean suggestedChanged = previousSuggested != null
                && domain.getSuggestedPrice() != null
                && Math.abs(previousSuggested - domain.getSuggestedPrice()) >= 0.01;
        if (suggestedChanged) {
            if (previousPrice != null && Math.abs(previousPrice - previousSuggested) < 0.01) {
                pkg.setPrice(domain.getSuggestedPrice());
            }
            pkg.setPriceReviewRequired(true);
            pkg.setPriceNotice("Component prices changed. Suggested package price is now "
                    + domain.getSuggestedPrice() + ". Review or edit the package price.");
        }
        packages.save(pkg);
    }

    private StoreOfferedPackage.PackageItem priceItem(Long storeId, StoreOfferedPackageItemEntity item) {
        StoreOfferedPackage.PackageItem line = new StoreOfferedPackage.PackageItem();
        line.setItemType(item.getItemType());
        line.setItemId(item.getItemId());
        line.setQuantity(item.getQuantity() < 1 ? 1 : item.getQuantity());
        if ("SERVICE".equals(item.getItemType())) {
            priceService(storeId, line);
        } else {
            priceProduct(storeId, line);
        }
        line.setDiscountPercent(discountPercent(line.getMrp(), line.getSellingPrice()));
        return line;
    }

    private void priceProduct(Long storeId, StoreOfferedPackage.PackageItem line) {
        StoreOfferedProductEntity offering = products.findById(line.getItemId())
                .filter(product -> Objects.equals(storeId, product.getStoreId()))
                .orElse(null);
        if (offering == null) {
            line.setName("Product " + line.getItemId());
            line.setSellingPrice(0d);
            line.setMrp(0d);
            line.setPurchaseCost(0d);
            return;
        }
        line.setName(offering.getAliasName());
        List<ProductLotEntity> available = lots.findAvailableLotsInFefoOrder(storeId, offering.getId(), Pageable.unpaged());
        ProductLotEntity lot = available.isEmpty() ? null : available.get(0);
        line.setPurchaseCost(lot == null ? 0d : lot.getUnitPrice());
        Double selling = productPrices.resolve(storeId, offering.getId(), offering.getBusinessProductId())
                .map(StoreItemPrice::getPrice)
                .orElse(0d);
        line.setSellingPrice(selling);
        Double mrp = lot != null && lot.getMrp() != null ? lot.getMrp() : catalogProductMrp(offering.getBusinessProductId());
        line.setMrp(mrp != null ? mrp : selling);
    }

    private void priceService(Long storeId, StoreOfferedPackage.PackageItem line) {
        StoreOfferedServiceEntity offering = services.findById(line.getItemId())
                .filter(service -> Objects.equals(storeId, service.getStoreId()))
                .orElse(null);
        if (offering == null) {
            line.setName("Service " + line.getItemId());
            line.setSellingPrice(0d);
            line.setMrp(0d);
            line.setPurchaseCost(0d);
            return;
        }
        line.setName(offering.getAliasName());
        BusinessServiceEntity master = offering.getBusinessServiceId() == null ? null
                : businessServices.findById(offering.getBusinessServiceId()).orElse(null);
        line.setPurchaseCost(master != null && master.getMinCost() != null ? master.getMinCost().doubleValue() : 0d);
        Double selling = prices.findActivePrices(Item.SERVICE.getType(), offering.getId(), PageRequest.of(0, 1))
                .stream().findFirst().map(price -> price.getPrice()).orElse(null);
        if (selling == null && master != null && master.getAmount() != null) {
            selling = master.getAmount().doubleValue();
        }
        line.setSellingPrice(selling == null ? 0d : selling);
        Double mrp = master != null && master.getMrp() != null ? master.getMrp().doubleValue() : line.getSellingPrice();
        line.setMrp(mrp);
    }

    private Double catalogProductMrp(Long businessProductId) {
        if (businessProductId == null) return null;
        return businessProducts.findById(businessProductId)
                .map(BusinessProductEntity::getMrp)
                .map(Float::doubleValue)
                .orElse(null);
    }

    private static double value(Double amount) {
        return amount == null ? 0d : amount;
    }

    private static double round(double amount) {
        return Math.round(amount * 100.0) / 100.0;
    }

    private static Double discountPercent(Double mrp, Double selling) {
        if (mrp == null || selling == null || mrp <= 0 || selling >= mrp) return 0d;
        return round(((mrp - selling) / mrp) * 100);
    }
}
