package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreItemPriceEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ProductSellingPriceResolver {
    private final ProductLotRepository lotRepository;
    private final StoreItemPriceHandleRepository priceRepository;
    private final StoreItemPriceEntityMapper priceMapper;
    private final BusinessProductJpaRepository businessProductRepository;

    /**
     * The first available priced FEFO lot sets the displayed and order-line selling price.
     * Without a priced lot, use the store offering price before the business catalog amount.
     */
    public Optional<StoreItemPrice> resolve(Long storeId, Long offeringId, Long businessProductId) {
        return resolve(lotRepository.findAvailableLotsInFefoOrder(storeId, offeringId, Pageable.unpaged()), offeringId, businessProductId);
    }

    public Optional<StoreItemPrice> resolveForCheckout(Long storeId, Long offeringId, Long businessProductId) {
        return resolve(lotRepository.findAvailableLotsInFefoOrderForUpdate(storeId, offeringId, Pageable.unpaged()), offeringId, businessProductId);
    }

    private Optional<StoreItemPrice> resolve(List<ProductLotEntity> lots, Long offeringId, Long businessProductId) {
        for (ProductLotEntity lot : lots) {
            var price = priceRepository.findActivePrices(Item.ProductLot.getType(), lot.getId(), PageRequest.of(0, 1))
                    .stream().findFirst().map(priceMapper::toDomain);
            if (price.isPresent()) {
                return price;
            }
        }
        var storePrice = priceRepository.findActivePrices(Item.PRODUCT.getType(), offeringId, PageRequest.of(0, 1))
                .stream().findFirst().map(priceMapper::toDomain);
        if (storePrice.isPresent()) return storePrice;
        if (businessProductId == null) {
            return Optional.empty();
        }
        return businessProductRepository.findById(businessProductId)
                .filter(master -> master.getAmount() != null)
                .map(master -> StoreItemPrice.builder()
                        .itemId(offeringId)
                        .itemType(Item.PRODUCT.getType())
                        .price(master.getAmount().doubleValue())
                        .currency(master.getCurrency())
                        .status(1)
                        .build());
    }
}
