package biz.craftline.server.feature.gstcompliance.application;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.gstcompliance.api.dto.BusinessGstConfigDTO;
import biz.craftline.server.feature.gstcompliance.infra.entity.PlatformGstConfigEntity;
import biz.craftline.server.feature.gstcompliance.infra.repository.PlatformGstConfigRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GstComplianceServiceTest {
    @Mock PlatformGstConfigRepository platformRepository;
    @Mock BusinessEntityJpaRepository businessRepository;
    @Mock StoreRepository storeRepository;
    @Mock ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock StoreOfferedPackageRepository storeOfferedPackageRepository;
    @Mock StoreSubscriptionPackageRepository storeSubscriptionPackageRepository;
    @Mock BusinessProductJpaRepository businessProductJpaRepository;
    @Mock BusinessServicesJpaRepository businessServicesJpaRepository;
    @Mock SecurityContextService securityContextService;
    @Mock BusinessActionAuthorization businessAuthorization;
    @InjectMocks GstComplianceService service;

    @Test
    void rejectsSavingAnotherBusinessStore() {
        BusinessEntity own = business(1L);
        StoreEntity foreign = store(9L, business(2L));
        when(businessRepository.findById(1L)).thenReturn(Optional.of(own));
        when(storeRepository.findById(9L)).thenReturn(Optional.of(foreign));
        BusinessGstConfigDTO request = new BusinessGstConfigDTO();
        request.setStoreId(9L);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.saveBusiness(1L, request));

        assertEquals("Store does not belong to this business", error.getMessage());
        verify(businessRepository, never()).save(any());
        verify(storeRepository, never()).save(any());
    }

    @Test
    void readsHsnFromTheSellingStoresOffering() {
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store(1L, business(1L))));
        when(platformRepository.findById(1L)).thenReturn(Optional.of(new PlatformGstConfigEntity()));
        StoreOfferedProductEntity foreign = new StoreOfferedProductEntity();
        foreign.setId(5L);
        foreign.setStoreId(2L);
        foreign.setBusinessProductId(50L);
        StoreOfferedProductEntity own = new StoreOfferedProductEntity();
        own.setId(8L);
        own.setStoreId(1L);
        own.setBusinessProductId(5L);
        when(productsOfferedByStoreRepository.findById(5L)).thenReturn(Optional.of(foreign));
        when(productsOfferedByStoreRepository.findByStoreIdAndBusinessProductId(1L, 5L)).thenReturn(Optional.of(own));
        BusinessProductEntity product = new BusinessProductEntity();
        product.setHsnCode("9615");
        when(businessProductJpaRepository.findById(5L)).thenReturn(Optional.of(product));
        OrderItem item = OrderItem.builder().itemType(1L).itemIId(5L).build();

        service.normalizeOrderItems(1L, List.of(item));

        assertEquals("9615", item.getHsnSac());
    }

    private static BusinessEntity business(Long id) {
        BusinessEntity business = new BusinessEntity();
        business.setId(id);
        return business;
    }

    private static StoreEntity store(Long id, BusinessEntity business) {
        StoreEntity store = new StoreEntity();
        store.setId(id);
        store.setBusiness(business);
        return store;
    }
}
