package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.ordermanagement.application.service.OrderCatalogPriceResolver;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StaffPricingService {
    private final StaffAvailabilityService staff;
    private final SecurityContextService security;
    private final StoreRepository stores;
    private final OrderCatalogPriceResolver catalogPrices;

    public record Pricing(String currency, Map<Long, Double> defaults, List<StaffAvailabilityService.ServicePrice> prices) {}

    @Transactional(readOnly = true)
    public Pricing pricing(Long storeId) {
        security.validateStoreAccess(storeId);
        var rota = staff.rota(storeId);
        Map<Long, Double> defaults = new LinkedHashMap<>();
        for (var service : rota.services()) {
            catalogPrices.resolvePreviewUnitPrice(storeId, OrderItem.builder().itemType(3L).itemIId(service.id()).build())
                    .ifPresent(price -> defaults.put(service.id(), price));
        }
        String currency = stores.findById(storeId).map(store -> StoreCurrency.code(store.getCountryCode())).orElse("INR");
        return new Pricing(currency, defaults, staff.prices(storeId));
    }
}
