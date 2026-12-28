package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.application.service.PackagePricingService;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageTermRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderCatalogPriceResolverTest {

    @Mock ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock BusinessServicesJpaRepository businessServicesJpaRepository;
    @Mock StoreItemPriceHandleRepository storeItemPriceHandleRepository;
    @Mock ProductSellingPriceResolver productSellingPriceResolver;
    @Mock StoreOfferedPackageRepository storeOfferedPackageRepository;
    @Mock PackagePricingService packagePricingService;
    @Mock StoreSubscriptionPackageRepository storeSubscriptionPackageRepository;
    @Mock StoreSubscriptionPackageTermRepository storeSubscriptionPackageTermRepository;

    @InjectMocks OrderCatalogPriceResolver resolver;

    @Test
    void resolvesLegacyBusinessProductIdToOfferingBeforePricing() {
        StoreOfferedProductEntity offering = new StoreOfferedProductEntity();
        offering.setId(50L);
        offering.setStoreId(1L);
        offering.setBusinessProductId(10L);
        when(productsOfferedByStoreRepository.findByStoreIdAndBusinessProductId(1L, 10L))
                .thenReturn(Optional.of(offering));

        when(productSellingPriceResolver.resolveForCheckout(1L, 50L, 10L))
                .thenReturn(Optional.of(StoreItemPrice.builder().itemId(81L).price(180.0).build()));

        OrderItem item = OrderItem.builder().itemType(1L).itemIId(10L).build();
        Optional<Double> resolved = resolver.resolveUnitPrice(1L, item);
        assertEquals(Optional.of(180.0), resolved);
    }

    @Test
    void offeringIdTakesPrecedenceOverMasterId() {
        StoreOfferedProductEntity offering = new StoreOfferedProductEntity();
        offering.setId(50L);
        offering.setStoreId(1L);
        offering.setBusinessProductId(10L);
        when(productsOfferedByStoreRepository.findById(50L))
                .thenReturn(Optional.of(offering));
        when(productSellingPriceResolver.resolveForCheckout(1L, 50L, 10L))
                .thenReturn(Optional.of(StoreItemPrice.builder().price(200.0).build()));

        OrderItem item = OrderItem.builder().itemType(1L).itemIId(50L).build();
        assertEquals(Optional.of(200.0), resolver.resolveUnitPrice(1L, item));
    }

    @Test
    void serviceOfferingIdTakesPrecedenceOverMasterId() {
        var offering = new biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setStoreId(1L);
        offering.setBusinessServiceId(12L);
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));
        var price = new biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity();
        price.setPrice(150.0);
        when(storeItemPriceHandleRepository.findActivePrices(anyLong(), eq(6L), any())).thenReturn(java.util.List.of(price));

        OrderItem item = OrderItem.builder().itemType(3L).itemIId(6L).build();
        assertEquals(Optional.of(150.0), resolver.resolveUnitPrice(1L, item));
        org.mockito.Mockito.verify(servicesOfferedByStoreRepository, org.mockito.Mockito.never())
                .findByStoreIdAndBusinessServiceId(anyLong(), anyLong());
    }

    @Test
    void emptyWhenNoCatalogPrice() {
        when(productsOfferedByStoreRepository.findByStoreIdAndBusinessProductId(1L, 10L))
                .thenReturn(Optional.empty());
        when(productsOfferedByStoreRepository.findById(10L)).thenReturn(Optional.empty());

        OrderItem item = OrderItem.builder().itemType(1L).itemIId(10L).build();
        assertTrue(resolver.resolveUnitPrice(1L, item).isEmpty());
    }

    @Test
    void resolvesActivePackagePriceForTheStore() {
        StoreOfferedPackageEntity pkg = new StoreOfferedPackageEntity();
        pkg.setId(9L);
        pkg.setStoreId(1L);
        pkg.setStatus(1);
        pkg.setAvailable(true);
        pkg.setPrice(210.0);
        when(storeOfferedPackageRepository.findById(9L)).thenReturn(Optional.of(pkg));

        OrderItem item = OrderItem.builder().itemType(4L).itemIId(9L).build();
        assertEquals(Optional.of(210.0), resolver.resolveUnitPrice(1L, item));
    }
}
