package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreItemPriceEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductSellingPriceResolverTest {
    @Mock ProductLotRepository lotRepository;
    @Mock StoreItemPriceHandleRepository priceRepository;
    @Mock StoreItemPriceEntityMapper priceMapper;
    @Mock BusinessProductJpaRepository businessProductRepository;
    @InjectMocks ProductSellingPriceResolver resolver;

    @Test
    void catalogAndCheckoutReadActualLotPriceRatherThanOfferingId() {
        ProductLotEntity next = ProductLotEntity.builder().id(81L).productId(50L).storeId(1L).build();
        StoreItemPriceEntity entity = StoreItemPriceEntity.builder().itemId(81L).price(180.0).build();
        StoreItemPrice price = StoreItemPrice.builder().itemId(81L).price(180.0).build();
        PageRequest first = PageRequest.of(0, 1);
        when(lotRepository.findAvailableLotsInFefoOrder(1L, 50L, Pageable.unpaged())).thenReturn(List.of(ProductLotEntity.builder().id(80L).build(), next));
        when(lotRepository.findAvailableLotsInFefoOrderForUpdate(1L, 50L, Pageable.unpaged())).thenReturn(List.of(ProductLotEntity.builder().id(80L).build(), next));
        when(priceRepository.findActivePrices(2L, 80L, first)).thenReturn(List.of());
        when(priceRepository.findActivePrices(2L, 81L, first)).thenReturn(List.of(entity));
        when(priceMapper.toDomain(entity)).thenReturn(price);

        assertEquals(Optional.of(price), resolver.resolve(1L, 50L, 10L));
        assertEquals(Optional.of(price), resolver.resolveForCheckout(1L, 50L, 10L));
        verify(priceRepository, never()).findActivePrices(2L, 50L, first);
    }

    @Test
    void storePricePrecedesCatalogOnlyForItsOffering() {
        var row = StoreItemPriceEntity.builder().itemId(50L).itemType(3L).price(65.0).build();
        var local = StoreItemPrice.builder().itemId(50L).itemType(3L).price(65.0).build();
        when(priceRepository.findActivePrices(3L, 50L, PageRequest.of(0, 1))).thenReturn(List.of(row));
        when(priceMapper.toDomain(row)).thenReturn(local);
        var master = new BusinessProductEntity();
        master.setAmount(90f);
        when(businessProductRepository.findById(10L)).thenReturn(Optional.of(master));
        assertEquals(local, resolver.resolve(1L, 50L, 10L).orElseThrow());
        assertEquals(local, resolver.resolveForCheckout(1L, 50L, 10L).orElseThrow());
        assertEquals(90.0, resolver.resolve(2L, 51L, 10L).orElseThrow().getPrice());
    }

    @Test
    void allAvailableLotsUnpricedUsesBusinessDefault() {
        ProductLotEntity next = ProductLotEntity.builder().id(81L).productId(50L).storeId(1L).build();
        PageRequest first = PageRequest.of(0, 1);
        when(lotRepository.findAvailableLotsInFefoOrder(1L, 50L, Pageable.unpaged())).thenReturn(List.of(next));
        when(priceRepository.findActivePrices(2L, 81L, first)).thenReturn(List.of());
        BusinessProductEntity master = new BusinessProductEntity();
        master.setAmount(200f);
        when(businessProductRepository.findById(10L)).thenReturn(Optional.of(master));

        StoreItemPrice price = resolver.resolve(1L, 50L, 10L).orElseThrow();
        assertEquals(200.0, price.getPrice());
        assertEquals(50L, price.getItemId());
    }
}
