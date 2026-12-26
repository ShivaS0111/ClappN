package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreItemPriceEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.PageRequest;
import jakarta.persistence.EntityNotFoundException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StoreItemPriceServiceIdorTest {

    @Mock private ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock private ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    @Mock private ProductLotRepository productLotRepository;
    @Mock private StoreItemPriceEntityMapper mapper;
    @Mock private StoreItemPriceHandleRepository repository;
    @Mock private SecurityContextService securityContextService;
    @Mock private PackagePricingService packagePricingService;

    @InjectMocks
    private StoreItemPriceServiceImpl service;

    @Test
    void productPriceRequiresScopedCreateThenUpdatePermission() {
        var offering = StoreOfferedProductEntity.builder().id(10L).storeId(2L).build();
        when(productsOfferedByStoreRepository.findById(10L)).thenReturn(Optional.of(offering));
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(2L));
        assertThrows(IllegalArgumentException.class, () -> service.setProductPrice(10L, -1, 5L));
        assertThrows(IllegalArgumentException.class, () -> service.setProductPrice(10L, 1.234, 5L));
        assertThrows(AccessDeniedException.class, () -> service.setProductPrice(10L, 65, 5L));
        when(securityContextService.hasPermission("pricing.create")).thenReturn(true);
        service.setProductPrice(10L, 65, 5L);
        verify(repository).saveAndFlush(argThat(p -> p.getItemId() == 10L && p.getItemType() == 3L
                && p.getPrice() == 65 && p.getCreatedBy() == 5L));
        var old = StoreItemPriceEntity.builder().price(65.0).build();
        when(repository.findActivePrices(3L, 10L, PageRequest.of(0, 1))).thenReturn(List.of(old));
        assertThrows(AccessDeniedException.class, () -> service.setProductPrice(10L, 70, 5L));
        when(securityContextService.hasPermission("pricing.update")).thenReturn(true);
        service.setProductPrice(10L, 70, 5L);
        assertNotNull(old.getValidTo());
        verify(packagePricingService, times(2)).refreshProduct(2L, 10L);
    }

    @Test
    void findByLotId_doesNotResolveOfferingId() {
        when(productLotRepository.findById(5L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> service.findByLotId(5L));
        verifyNoInteractions(productsOfferedByStoreRepository);
        verify(repository, never()).findByItemIdAndItemType(anyLong(), anyLong());
    }

    @Test
    void createCannotOverwriteAndUpdateCannotCreate() {
        ProductLotEntity lot = ProductLotEntity.builder().id(5L).storeId(2L).productId(10L).build();
        StoreItemPrice input = StoreItemPrice.builder().itemId(5L).price(10.0).build();
        StoreItemPriceEntity existing = StoreItemPriceEntity.builder().id(3L).build();
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(2L));
        when(productsOfferedByStoreRepository.findById(10L)).thenReturn(Optional.of(StoreOfferedProductEntity.builder().id(10L).storeId(2L).build()));
        when(productLotRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(lot));
        when(repository.findActivePrices(Item.ProductLot.getType(), 5L, PageRequest.of(0, 1)))
                .thenReturn(List.of(existing), List.of());
        assertThrows(IllegalStateException.class, () -> service.addLotPrice(input));
        assertThrows(EntityNotFoundException.class, () -> service.updateLotPrice(input));
        verify(repository, never()).save(any());
    }

    @Test
    void updateClosesCurrentPriceAndInsertsLotPrice() {
        ProductLotEntity lot = ProductLotEntity.builder().id(5L).storeId(2L).productId(10L).build();
        StoreItemPrice input = StoreItemPrice.builder().id(3L).itemId(5L).price(12.0).build();
        StoreItemPriceEntity existing = StoreItemPriceEntity.builder().id(3L).build();
        StoreItemPriceEntity replacement = StoreItemPriceEntity.builder().itemId(5L).itemType(2L).price(12.0).build();
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(2L));
        when(productsOfferedByStoreRepository.findById(10L)).thenReturn(Optional.of(StoreOfferedProductEntity.builder().id(10L).storeId(2L).build()));
        when(productLotRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(lot));
        when(repository.findActivePrices(2L, 5L, PageRequest.of(0, 1))).thenReturn(List.of(existing));
        when(mapper.toEntity(input)).thenReturn(replacement);
        when(repository.save(any(StoreItemPriceEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toDomain(replacement)).thenReturn(input);
        assertEquals(input, service.updateLotPrice(input).orElseThrow());
        assertEquals(2L, input.getItemType());
        assertNotNull(existing.getValidTo());
        verify(repository).save(existing);
        verify(repository).save(replacement);
    }
}
