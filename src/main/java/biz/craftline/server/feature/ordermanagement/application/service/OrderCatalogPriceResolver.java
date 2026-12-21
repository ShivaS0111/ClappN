package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Resolves sell price for an order line:
 * Products use the next available FEFO lot selling price, then the business catalog amount.
 * Services use the configured store price, then the business catalog amount.
 * <p>
 * Order itemType convention (FE/orderService): 1 = PRODUCT, 2 = VIRTUAL, 3 = SERVICE.
 * Returns empty when no price can be resolved.
 */
@Component
@RequiredArgsConstructor
public class OrderCatalogPriceResolver {

    /** Matches existing placeOrder allocation: itemType 1 = physical product. */
    private static final long ORDER_TYPE_PRODUCT = 1L;
    private static final long ORDER_TYPE_SERVICE = 3L;

    private final ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final BusinessServicesJpaRepository businessServicesJpaRepository;
    private final StoreItemPriceHandleRepository storeItemPriceHandleRepository;
    private final ProductSellingPriceResolver productSellingPriceResolver;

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
        return Optional.empty();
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
