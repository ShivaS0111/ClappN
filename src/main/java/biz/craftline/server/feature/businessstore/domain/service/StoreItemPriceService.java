package biz.craftline.server.feature.businessstore.domain.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.api.dto.ItemKey;
import biz.craftline.server.feature.businessstore.api.dto.StoreItemPriceDTO;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public interface StoreItemPriceService {

    void setProductPrice(Long offeringId, double price, long userId);
    boolean hasProductPrice(Long offeringId);
    void seedProductPrice(Long offeringId, double price, long userId);
    void seedServicePrice(Long offeringId, double price, long userId);
    boolean hasServicePrice(Long offeringId);

    StoreItemPrice save(StoreItemPrice entity);


    List<StoreItemPrice> findAllByServiceId(Long serviceId);

    List<StoreItemPrice> findAllByLotId(Long lotId);
    List<StoreItemPrice> findAllByStoreProductId(Long productId);

    Optional<StoreItemPrice> findByLotId(Long productLotId);

    Optional<StoreItemPrice> findByServiceId(Long productLotId);

    Optional<StoreItemPrice> updateServicePrice(StoreItemPrice itemPrice);

    Optional<StoreItemPrice> addLotPrice(StoreItemPrice itemPrice);

    Optional<StoreItemPrice> updateLotPrice(StoreItemPrice itemPrice);

    StoreItemPrice getLatestPriceForProduct(Long productLotId);

    List<StoreItemPrice> findLatestPricesForProductsInStores(List<Long> ids, Item item);
}
