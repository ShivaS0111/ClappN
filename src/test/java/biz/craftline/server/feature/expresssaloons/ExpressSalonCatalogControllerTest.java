package biz.craftline.server.feature.expresssaloons;

import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.StoreInventoryRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;

class ExpressSalonCatalogControllerTest {
    private final StoreRepository stores = mock(StoreRepository.class);
    private final ProductsOfferedByStoreRepository products = mock(ProductsOfferedByStoreRepository.class);
    private final BusinessProductJpaRepository productCatalog = mock(BusinessProductJpaRepository.class);

    @Test
    void disabledStorefrontDoesNotQueryStoreData() {
        var response = controller(0).catalog().getBody();
        assertNotNull(response);
        assertEquals(List.of(), response.getData());
        verifyNoInteractions(stores, products, productCatalog);
    }

    @Test
    void omitsInactiveBranchesAndForeignOfferings() {
        var business = BusinessEntity.builder().id(7L).businessName("Express Saloons").status(1).build();
        var active = StoreEntity.builder().id(10L).storeName("Hitech City").status(1).business(business).build();
        var inactive = StoreEntity.builder().id(11L).storeName("Banjara Hills").status(0).business(business).build();
        when(stores.findByBusinessId(7L)).thenReturn(List.of(active, inactive));
        when(products.findProductsByStoreIdInList(List.of(10L))).thenReturn(List.of(
                StoreOfferedProductEntity.builder().id(50L).businessId(8L).businessProductId(70L).build()));

        var response = controller(7).catalog().getBody();
        assertNotNull(response);
        assertEquals(List.of(10L), response.getData().stream().map(ExpressSalonCatalogController.Branch::id).toList());
        assertEquals(List.of(), response.getData().get(0).products());
        verifyNoInteractions(productCatalog);
    }

    private ExpressSalonCatalogController controller(long businessId) {
        return new ExpressSalonCatalogController(businessId, stores, products,
                mock(ServicesOfferedByStoreRepository.class), productCatalog,
                mock(BusinessServicesJpaRepository.class), mock(StoreInventoryRepository.class),
                mock(ProductSellingPriceResolver.class), mock(StoreItemPriceHandleRepository.class));
    }
}
