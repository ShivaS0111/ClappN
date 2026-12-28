package biz.craftline.server.feature.inventorymanagement.application.service;

import biz.craftline.server.feature.inventorymanagement.api.dto.LotSalesSummaryDTO;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLot;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderItemStatus;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderStatus;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

class LotSalesQueryTest {

    @Mock private ProductLotService lotService;
    @Mock private OrderAllocatedLotRepository allocatedLotRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private biz.craftline.server.feature.businessstore.application.service.PackagePricingService packagePricingService;

    @InjectMocks
    private LotSalesQuery lotSalesQuery;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(lotService.getLotById(1L)).thenReturn(ProductLot.builder().id(1L).build());
    }

    @Test
    void separatesEqualPricesInDifferentCurrencies() {
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(allocation(11L, 2), allocation(12L, 1)));
        var gbp = item(25, 2, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED);
        gbp.getOrder().setCurrencyCode("GBP");
        when(orderItemRepository.findById(11L)).thenReturn(Optional.of(gbp));
        when(orderItemRepository.findById(12L)).thenReturn(Optional.of(item(25, 1, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED)));
        var summary = lotSalesQuery.summarize(1L);
        assertEquals(java.util.Map.of("GBP", 50.0, "INR", 25.0), summary.getTotalsByCurrency());
        assertEquals(2, summary.getLines().size());
        org.junit.jupiter.api.Assertions.assertNull(summary.getTotal());
    }

    @Test
    void groupsCompletedSalesByUnitPrice() {
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(
                allocation(11L, 10),
                allocation(12L, 21),
                allocation(13L, 4)
        ));
        when(orderItemRepository.findById(11L)).thenReturn(Optional.of(item(120, 10, OrderItemStatus.PENDING, OrderStatus.COMPLETED)));
        when(orderItemRepository.findById(12L)).thenReturn(Optional.of(item(100, 21, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED)));
        when(orderItemRepository.findById(13L)).thenReturn(Optional.of(item(120, 4, OrderItemStatus.PENDING, OrderStatus.COMPLETED)));

        LotSalesSummaryDTO summary = lotSalesQuery.summarize(1L);

        assertEquals(3780.0, summary.getTotal());
        assertEquals(2, summary.getLines().size());
        assertEquals(14, summary.getLines().get(0).getQuantity());
        assertEquals(120.0, summary.getLines().get(0).getUnitPrice());
        assertEquals(1680.0, summary.getLines().get(0).getAmount());
        assertEquals(21, summary.getLines().get(1).getQuantity());
        assertEquals(100.0, summary.getLines().get(1).getUnitPrice());
        assertEquals(2100.0, summary.getLines().get(1).getAmount());
        assertEquals(0.0, summary.getLines().get(0).getDiscount());
    }

    @Test
    void subtractsLineAndBillDiscountsFromReceivedAmount() {
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(
                allocation(15L, 3),
                allocation(14L, 1),
                allocation(2L, 1)
        ));
        when(orderItemRepository.findById(15L)).thenReturn(Optional.of(discountedItem(35, 3, 5.0, null)));
        when(orderItemRepository.findById(14L)).thenReturn(Optional.of(discountedItem(30, 1, 0.0, null)));
        when(orderItemRepository.findById(2L)).thenReturn(Optional.of(discountedItem(30, 1, 0.0, new BigDecimal("6.00"))));

        LotSalesSummaryDTO summary = lotSalesQuery.summarize(1L);

        assertEquals(154.0, summary.getTotal());
        assertEquals(2, summary.getLines().size());
        assertEquals(3, summary.getLines().get(0).getQuantity());
        assertEquals(35.0, summary.getLines().get(0).getUnitPrice());
        assertEquals(5.0, summary.getLines().get(0).getDiscount());
        assertEquals(100.0, summary.getLines().get(0).getAmount());
        assertEquals(2, summary.getLines().get(1).getQuantity());
        assertEquals(30.0, summary.getLines().get(1).getUnitPrice());
        assertEquals(6.0, summary.getLines().get(1).getDiscount());
        assertEquals(54.0, summary.getLines().get(1).getAmount());
    }

    @Test
    void skipsIncompleteCancelledAndReturnedSales() {
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(
                allocation(21L, 2),
                allocation(22L, 3),
                allocation(23L, 1)
        ));
        when(orderItemRepository.findById(21L)).thenReturn(Optional.of(item(25, 2, OrderItemStatus.PENDING, OrderStatus.READY_FOR_PICKUP)));
        when(orderItemRepository.findById(22L)).thenReturn(Optional.of(item(25, 3, OrderItemStatus.CANCELLED, OrderStatus.COMPLETED)));
        when(orderItemRepository.findById(23L)).thenReturn(Optional.of(item(25, 1, OrderItemStatus.RETURNED, OrderStatus.COMPLETED)));

        LotSalesSummaryDTO summary = lotSalesQuery.summarize(1L);

        assertEquals(0.0, summary.getTotal());
        assertEquals(0, summary.getLines().size());
    }

    @Test
    void countsPickupAndDeliveredSales() {
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(allocation(10L, 1), allocation(11L, 1)));
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(item(20, 1, OrderItemStatus.DELIVERED, OrderStatus.PICKUP_COMPLETED)));
        when(orderItemRepository.findById(11L)).thenReturn(Optional.of(item(30, 1, OrderItemStatus.DELIVERED, OrderStatus.DELIVERED)));

        assertEquals(50, lotSalesQuery.summarize(1L).getTotal());
    }

    @Test
    void splitsPackageRevenueByComponentValue() {
        when(lotService.getLotById(1L)).thenReturn(ProductLot.builder().id(1L).productId(7L).build());
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(allocation(10L, 4)));
        OrderItemEntity combo = item(200, 2, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED);
        combo.setItemType(4L);
        combo.setBillDiscountShare(BigDecimal.valueOf(40));
        combo.setPackageContents("[{\"itemType\":\"PRODUCT\",\"itemId\":7,\"quantity\":2,\"unitPrice\":25},"
                + "{\"itemType\":\"SERVICE\",\"itemId\":8,\"quantity\":1,\"unitPrice\":150}]");
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(combo));

        LotSalesSummaryDTO summary = lotSalesQuery.summarize(1L);

        assertEquals(25, summary.getLines().get(0).getUnitPrice());
        assertEquals(10, summary.getLines().get(0).getDiscount());
        assertEquals(90, summary.getTotal());
    }

    @Test
    void usesCurrentComponentPricesForOlderPackageSales() {
        when(lotService.getLotById(1L)).thenReturn(ProductLot.builder().id(1L).productId(7L).build());
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(allocation(10L, 2)));
        OrderItemEntity combo = item(210, 1, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED);
        combo.setItemType(4L);
        combo.getOrder().setStoreId(1L);
        combo.setPackageContents("[{\"itemType\":\"PRODUCT\",\"itemId\":7,\"quantity\":2},"
                + "{\"itemType\":\"SERVICE\",\"itemId\":8,\"quantity\":1}]");
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(combo));
        when(packagePricingService.currentSellingPrice(1L, "PRODUCT", 7L)).thenReturn(30d);
        when(packagePricingService.currentSellingPrice(1L, "SERVICE", 8L)).thenReturn(150d);

        assertEquals(60, lotSalesQuery.summarize(1L).getTotal());
    }

    @Test
    void usesCurrentPackageContentsWhenSaleHasNoSnapshot() {
        when(lotService.getLotById(1L)).thenReturn(ProductLot.builder().id(1L).productId(7L).build());
        when(allocatedLotRepository.findByProductLotId(1L)).thenReturn(List.of(allocation(10L, 2)));
        OrderItemEntity combo = item(210, 1, OrderItemStatus.DELIVERED, OrderStatus.COMPLETED);
        combo.setItemType(4L);
        combo.setItemId(3L);
        combo.getOrder().setStoreId(1L);
        when(orderItemRepository.findById(10L)).thenReturn(Optional.of(combo));
        when(packagePricingService.currentContents(1L, 3L)).thenReturn(
                biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson.read(
                        "[{\"itemType\":\"PRODUCT\",\"itemId\":7,\"quantity\":2,\"unitPrice\":30},"
                                + "{\"itemType\":\"SERVICE\",\"itemId\":8,\"quantity\":1,\"unitPrice\":150}]"));

        assertEquals(60, lotSalesQuery.summarize(1L).getTotal());
    }

    private static OrderAllocatedLotEntity allocation(Long itemId, int quantity) {
        return OrderAllocatedLotEntity.builder()
                .orderItemId(itemId)
                .productLotId(1L)
                .allocatedQuantity(quantity)
                .build();
    }

    private static OrderItemEntity item(double price, OrderItemStatus status, OrderStatus orderStatus) {
        return item(price, 1, status, orderStatus);
    }

    private static OrderItemEntity item(double price, int quantity, OrderItemStatus status, OrderStatus orderStatus) {
        OrderEntity order = new OrderEntity();
        order.setStatus(orderStatus.name());
        OrderItemEntity item = new OrderItemEntity();
        item.setPrice(price);
        item.setQuantity(quantity);
        item.setStatus(status);
        item.setOrder(order);
        return item;
    }

    private static OrderItemEntity discountedItem(double price, int quantity, double lineDiscount, BigDecimal billShare) {
        OrderItemEntity item = item(price, quantity, OrderItemStatus.PENDING, OrderStatus.COMPLETED);
        item.setQuantity(quantity);
        item.setDiscountAmount(lineDiscount);
        item.setBillDiscountShare(billShare);
        return item;
    }
}
