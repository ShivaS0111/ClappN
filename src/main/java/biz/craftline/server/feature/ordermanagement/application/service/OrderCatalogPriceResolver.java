package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.application.service.PackagePricingService;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageTermRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Resolves sell price for an order line:
 * Products use the next available FEFO lot selling price, then the business catalog amount.
 * Services use the configured store price, then the business catalog amount.
 * Packages use the current package price after a live component refresh.
 * <p>
 * Order itemType convention (FE/orderService): 1 = PRODUCT, 2 = VIRTUAL, 3 = SERVICE, 4 = PACKAGE, 5 = SUBSCRIPTION.
 * Returns empty when no price can be resolved.
 */
@Component
@RequiredArgsConstructor
public class OrderCatalogPriceResolver {

    /** Matches existing placeOrder allocation: itemType 1 = physical product. */
    private static final long ORDER_TYPE_PRODUCT = 1L;
    private static final long ORDER_TYPE_SERVICE = 3L;
    private static final long ORDER_TYPE_PACKAGE = 4L;
    private static final long ORDER_TYPE_SUBSCRIPTION = 5L;

    private final ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final BusinessServicesJpaRepository businessServicesJpaRepository;
    private final StoreItemPriceHandleRepository storeItemPriceHandleRepository;
    private final ProductSellingPriceResolver productSellingPriceResolver;
    private final StoreOfferedPackageRepository storeOfferedPackageRepository;
    private final PackagePricingService packagePricingService;
    private final StoreSubscriptionPackageRepository storeSubscriptionPackageRepository;
    private final StoreSubscriptionPackageTermRepository storeSubscriptionPackageTermRepository;

    public Optional<Double> resolveUnitPrice(Long storeId, OrderItem item) {
        return resolveUnitPrice(storeId, item, true);
    }

    public Optional<Double> resolvePreviewUnitPrice(Long storeId, OrderItem item) {
        return resolveUnitPrice(storeId, item, false);
    }

    private Optional<Double> resolveUnitPrice(Long storeId, OrderItem item, boolean checkout) {
        if (storeId == null || item == null || item.getItemIId() == null) {
            return Optional.empty();
        }
        Long type = item.getItemType();
        if (type == null || type == ORDER_TYPE_PRODUCT) {
            return resolveProduct(storeId, item.getItemIId(), checkout);
        }
        if (type == ORDER_TYPE_SERVICE) {
            return resolveService(storeId, item.getItemIId());
        }
        if (type == ORDER_TYPE_PACKAGE) {
            return resolvePackage(storeId, item.getItemIId());
        }
        if (type == ORDER_TYPE_SUBSCRIPTION) {
            return resolveSubscription(storeId, item.getItemIId(), item.getTermMonths());
        }
        return Optional.empty();
    }

    public Optional<StoreOfferedPackageEntity> findSellablePackage(Long storeId, Long packageId) {
        if (storeId == null || packageId == null) {
            return Optional.empty();
        }
        return storeOfferedPackageRepository.findById(packageId)
                .filter(pkg -> storeId.equals(pkg.getStoreId()))
                .filter(this::isSellablePackage);
    }

    private Optional<Double> resolveSubscription(Long storeId, Long packageId, Integer termMonths) {
        if (storeId == null || packageId == null || termMonths == null) {
            return Optional.empty();
        }
        StoreSubscriptionPackageEntity pkg = storeSubscriptionPackageRepository.findById(packageId).orElse(null);
        if (pkg == null || !storeId.equals(pkg.getStoreId()) || !Boolean.TRUE.equals(pkg.getActive())) {
            return Optional.empty();
        }
        return storeSubscriptionPackageTermRepository.findByPkg_IdAndTermMonths(packageId, termMonths)
                .map(term -> term.getPrice());
    }

    private Optional<Double> resolvePackage(Long storeId, Long packageId) {
        return findSellablePackage(storeId, packageId).map(pkg -> {
            packagePricingService.refreshPackage(pkg);
            return pkg.getPrice();
        }).filter(price -> price != null);
    }

    private boolean isSellablePackage(StoreOfferedPackageEntity pkg) {
        if (pkg.getStatus() != null && pkg.getStatus() == 0) {
            return false;
        }
        if (Boolean.FALSE.equals(pkg.getAvailable())) {
            return false;
        }
        return pkg.getExpiresAt() == null || !pkg.getExpiresAt().isBefore(LocalDate.now());
    }

    private Optional<Double> resolveProduct(Long storeId, Long catalogOrOfferingId, boolean checkout) {
        Optional<StoreOfferedProductEntity> offering = findProductOffering(storeId, catalogOrOfferingId);
        if (offering.isPresent()) {
            var product = offering.get();
            return (checkout
                    ? productSellingPriceResolver.resolveForCheckout(storeId, product.getId(), product.getBusinessProductId())
                    : productSellingPriceResolver.resolve(storeId, product.getId(), product.getBusinessProductId()))
                    .map(StoreItemPrice::getPrice);
        }
        return Optional.empty();
    }

    public Optional<Long> resolveProductOfferingId(Long storeId, Long catalogOrOfferingId) {
        return findProductOffering(storeId, catalogOrOfferingId).map(StoreOfferedProductEntity::getId);
    }

    private Optional<StoreOfferedProductEntity> findProductOffering(Long storeId, Long catalogOrOfferingId) {
        Optional<StoreOfferedProductEntity> offering = productsOfferedByStoreRepository.findById(catalogOrOfferingId)
                .filter(o -> storeId.equals(o.getStoreId()));
        if (offering.isPresent()) {
            return offering;
        }
        return productsOfferedByStoreRepository.findByStoreIdAndBusinessProductId(storeId, catalogOrOfferingId);
    }

    private Optional<Double> resolveService(Long storeId, Long catalogOrOfferingId) {
        Optional<StoreOfferedServiceEntity> offering =
                servicesOfferedByStoreRepository.findByStoreIdAndBusinessServiceId(storeId, catalogOrOfferingId);
        if (offering.isEmpty()) {
            offering = servicesOfferedByStoreRepository.findById(catalogOrOfferingId)
                    .filter(o -> storeId.equals(o.getStoreId()));
        }
        if (offering.isPresent()) {
            Optional<Double> storePrice = activePrice(offering.get().getId(), Item.SERVICE.getType());
            if (storePrice.isPresent()) {
                return storePrice;
            }
            Long masterId = offering.get().getBusinessServiceId();
            if (masterId != null) {
                return businessServiceDefault(masterId);
            }
        }
        return businessServiceDefault(catalogOrOfferingId);
    }

    private Optional<Double> activePrice(Long itemId, Long... itemTypes) {
        for (Long itemType : itemTypes) {
            List<StoreItemPriceEntity> rows = storeItemPriceHandleRepository.findActivePrices(
                    itemType, itemId, PageRequest.of(0, 1));
            if (rows != null && !rows.isEmpty() && rows.get(0).getPrice() != null) {
                return Optional.of(rows.get(0).getPrice());
            }
        }
        return Optional.empty();
    }

    private Optional<Double> businessServiceDefault(Long businessServiceId) {
        return businessServicesJpaRepository.findById(businessServiceId)
                .map(BusinessServiceEntity::getAmount)
                .map(Float::doubleValue);
    }
}
