package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionApplyResult;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.feature.ordermanagement.api.dto.DiscountMismatchDetails;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.OrderEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.mapper.OrderItemEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.domain.model.PaymentInfo;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock private OrderRepository repository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private OrderAllocationServiceImpl allocationService;
    @Mock private OrderAllocatedLotRepository allocatedLotRepository;
    @Mock private ProductLotService productLotService;
    @Mock private SecurityContextService securityContextService;
    @Mock private OrderCatalogPriceResolver orderCatalogPriceResolver;
    @Mock private PromotionService promotionService;
    @Mock private StoreRepository storeRepository;
    @Mock private BusinessActionAuthorization businessAuthorization;
    @Mock private biz.craftline.server.feature.customermanagement.domain.service.CustomerService customerService;
    @Mock private biz.craftline.server.feature.gstcompliance.application.GstComplianceService gstComplianceService;
    @Mock private biz.craftline.server.feature.businessstore.application.service.PackagePricingService packagePricingService;
    @Mock private biz.craftline.server.feature.ordermanagement.application.service.DeliveryRules deliveryRules;
    @Mock private biz.craftline.server.feature.ordermanagement.application.service.OrderPrescription prescriptions;
    @Mock private biz.craftline.server.feature.customermanagement.application.service.CustomerCreditService customerCredit;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void rejectsInactiveStoreBeforePricing() {
        when(storeRepository.lockSalesStatus(1L)).thenReturn(0);
        Order order = new Order();
        order.setStoreId(1L);
        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(order));
        verify(repository, never()).save(any());
    }

    @BeforeEach
    void stubCatalogPrice() {
        // Match production default unless a test overrides
        ReflectionTestUtils.setField(orderService, "acceptLowerClientDiscountDefault", true);
        lenient().when(storeRepository.lockSalesStatus(anyLong())).thenReturn(1);
        lenient().when(deliveryRules.charge(any(), any())).thenReturn(java.math.BigDecimal.ZERO.setScale(2));
        lenient().when(storeRepository.findById(anyLong())).thenReturn(Optional.empty());
        lenient().when(orderCatalogPriceResolver.resolveUnitPrice(any(), any()))
                .thenReturn(Optional.empty());
        lenient().when(orderCatalogPriceResolver.resolveProductOfferingId(any(), any()))
                .thenAnswer(invocation -> Optional.ofNullable(invocation.getArgument(1)));
        lenient().doAnswer(inv -> {
            var ctx = inv.getArgument(0, biz.craftline.server.feature.couponmanagement.application.service.PromotionOrderContext.class);
            BigDecimal subtotal = BigDecimal.ZERO;
            List<BigDecimal> zeros = new java.util.ArrayList<>();
            if (ctx != null && ctx.getLines() != null) {
                for (var line : ctx.getLines()) {
                    subtotal = subtotal.add(line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
                    zeros.add(BigDecimal.ZERO);
                }
            }
            return PromotionApplyResult.builder()
                    .subtotal(subtotal)
                    .totalLineDiscount(BigDecimal.ZERO)
                    .billDiscount(BigDecimal.ZERO)
                    .totalDiscount(BigDecimal.ZERO)
                    .payable(subtotal)
                    .appliedPromotionIds(List.of())
                    .lineDiscounts(zeros)
                    .build();
        }).when(promotionService).evaluateForOrder(any());
        var seller = new biz.craftline.server.feature.gstcompliance.application.GstComplianceService.SellerContext(
                new BusinessEntity(), new StoreEntity(), "36", "36", "INTRA",
                new biz.craftline.server.feature.gstcompliance.infra.entity.PlatformGstConfigEntity());
        var tcs = new biz.craftline.server.feature.gstcompliance.domain.GstRules.TcsSplit(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        lenient().when(gstComplianceService.settle(any(), any(), any(), any(), any()))
                .thenReturn(new biz.craftline.server.feature.gstcompliance.application.GstComplianceService.Settlement(
                        seller, BigDecimal.ZERO, tcs, BigDecimal.ZERO));
    }

    @Test
    void getAllOrders_adminAndEmptyScope() {
        when(securityContextService.getAccessibleStoreIds()).thenReturn(null);
        when(repository.findAll()).thenReturn(List.of());
        assertTrue(orderService.getAllOrders().isEmpty());

        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of());
        assertTrue(orderService.getAllOrders().isEmpty());
    }

    @Test
    void getOrdersByCustomerId_filtersByStore() {
        OrderEntity e1 = entity(1L, 1L);
        OrderEntity e2 = entity(2L, 99L);
        when(repository.findByCustomerId(5L)).thenReturn(List.of(e1, e2));
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(1L));

        List<Order> result = orderService.getOrdersByCustomerId(5L);
        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
    }

    @Test
    void getOrder_returnsNullWhenMissing() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertNull(orderService.getOrder(1L));
    }

    @Test
    void placeOrder1_persists() {
        Order order = new Order();
        order.setStoreId(1L);
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        Order result = orderService.placeOrder1(order);
        assertNotNull(result);
    }

    @Test
    void placeOrder_validatesItems() {
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of());
        assertThrows(IllegalArgumentException.class, () -> orderService.placeOrder(order));
    }

    @Test
    void manualDiscountRequiresOrderCreateInTargetBusinessBeforePricing() {
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(OrderItem.builder().itemType(1L).itemIId(10L).quantity(1).build()));
        order.setManualBillDiscountType("fixed");
        order.setManualBillDiscountValue(5.0);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(StoreEntity.builder()
                .business(BusinessEntity.builder().id(10L).build()).build()));
        doThrow(new AccessDeniedException("Target order.create denied")).when(businessAuthorization)
                .require(10L, "order.create");

        assertThrows(AccessDeniedException.class, () -> orderService.placeOrder(order));
        verify(businessAuthorization, never()).require(anyLong(), eq(ManualCheckoutDiscounts.PERMISSION));
        verifyNoInteractions(orderCatalogPriceResolver, promotionService, repository, orderItemRepository, allocationService);
    }

    @Test
    void manualDiscountRequiresDedicatedPermissionEvenWithTargetOrderCreate() {
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(OrderItem.builder().itemType(1L).itemIId(10L).quantity(1)
                .manualDiscountType("percentage").manualDiscountValue(10.0).build()));
        when(storeRepository.findById(1L)).thenReturn(Optional.of(StoreEntity.builder()
                .business(BusinessEntity.builder().id(10L).build()).build()));
        doNothing().when(businessAuthorization).require(10L, "order.create");
        doThrow(new AccessDeniedException("Target manual discount denied")).when(businessAuthorization)
                .require(10L, ManualCheckoutDiscounts.PERMISSION);

        assertThrows(AccessDeniedException.class, () -> orderService.placeOrder(order));
        verify(businessAuthorization).require(10L, "order.create");
        verifyNoInteractions(orderCatalogPriceResolver, promotionService, repository, orderItemRepository, allocationService);
    }
    @Test
    void placeOrder_successWithProductAllocation() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(2);
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(5.0));
        OrderEntity saved = entity(1L, 1L);
        OrderItemEntity itemEntity = new OrderItemEntity();
        itemEntity.setId(100L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenReturn(itemEntity);
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of(itemEntity));
        doNothing().when(securityContextService).validateStoreAccess(1L);

        Order result = orderService.placeOrder(order);
        assertNotNull(result);
        verify(allocationService).allocate(1L, 10L, 2, 100L);
        assertEquals(5.0, item.getPrice(), 0.001);
    }

    @Test
    void placeOrder_usesServerPriceIgnoresClient() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setPrice(1.0); // client attempt — must be ignored
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(99.0));
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            assertEquals(99.0, e.getPrice(), 0.001);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(99.0, item.getPrice(), 0.001);
    }

    @Test
    void placeBookingOrder_usesProfessionalPriceAndFallsBackToCatalog() {
        OrderItem cut = OrderItem.builder().itemType(3L).itemIId(10L).quantity(1).build();
        OrderItem wash = OrderItem.builder().itemType(3L).itemIId(11L).quantity(1).build();
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(cut, wash));
        when(orderCatalogPriceResolver.resolveUnitPrice(1L, wash)).thenReturn(Optional.of(99.0));
        when(repository.save(any())).thenReturn(entity(1L, 1L));
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        orderService.placeBookingOrder(order, java.util.Map.of(10L, new java.math.BigDecimal("150.00")));

        assertEquals(150.0, cut.getPrice(), 0.001);
        assertEquals(99.0, wash.getPrice(), 0.001);
    }

    @Test
    void placeOrder_mismatchHigherDiscount_notProceedable() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(50.0); // claimed more than entitled (0)
        Order order = new Order();
        order.setStoreId(1L);
        order.setBillDiscount(50.0);
        order.setTotalDiscount(50.0);
        order.setTotalAmount(50.0);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doNothing().when(securityContextService).validateStoreAccess(1L);

        DiscountMismatchException ex = assertThrows(DiscountMismatchException.class,
                () -> orderService.placeOrder(order));
        assertFalse(ex.getDetails().isProceedable());
        assertEquals(DiscountMismatchDetails.REASON_CLIENT_HIGHER, ex.getDetails().getReasonCode());
        assertTrue(ex.getDetails().getOptions().stream()
                .anyMatch(o -> DiscountMismatchDetails.OPT_RECONFIGURE.equals(o.getCode())));
        verify(repository, never()).save(any());
    }

    @Test
    void placeOrder_staleSubtotalCannotBeAcceptedAsLowerDiscount() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        Order order = new Order();
        order.setStoreId(1L);
        order.setSubtotal(575.0);
        order.setTotalDiscount(0.0);
        order.setTotalAmount(575.0);
        order.setAcceptLowerClientDiscount(true);
        order.setItems(List.of(item));
        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(499.0));

        DiscountMismatchException ex = assertThrows(DiscountMismatchException.class,
                () -> orderService.placeOrder(order));
        assertEquals("PRICE_CHANGED", ex.getDetails().getReasonCode());
        assertEquals(0, ex.getDetails().getServer().getTotalAmount().compareTo(new BigDecimal("499")));
        verify(repository, never()).save(any());
    }

    @Test
    void placeOrder_mismatchLowerDiscount_confirmServerFull() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0); // less than entitled 10
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        order.setDiscountResolution("APPLY_SERVER_FULL");
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .couponCode("SAVE10")
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(10.0, item.getDiscountAmount(), 0.001);
        assertEquals(90.0, order.getTotalAmount(), 0.001);
    }

    @Test
    void placeOrder_mismatchLowerDiscount_confirmClientClaimed() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        order.setDiscountResolution("APPLY_CLIENT_CLAIMED");
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .couponCode("SAVE10")
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(5.0, item.getDiscountAmount(), 0.001);
        assertEquals(95.0, order.getTotalAmount(), 0.001);
    }

    @Test
    void resolveAcceptLower_priority_requestStoreBusinessDefault() {
        assertTrue(orderService.resolveAcceptLowerClientDiscount(true, 1L));
        assertFalse(orderService.resolveAcceptLowerClientDiscount(false, 1L));

        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setAcceptLowerClientDiscount(false);
        BusinessEntity business = new BusinessEntity();
        business.setAcceptLowerClientDiscount(true);
        store.setBusiness(business);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        assertFalse(orderService.resolveAcceptLowerClientDiscount(null, 1L)); // store wins

        store.setAcceptLowerClientDiscount(null);
        assertTrue(orderService.resolveAcceptLowerClientDiscount(null, 1L)); // business

        business.setAcceptLowerClientDiscount(null);
        assertTrue(orderService.resolveAcceptLowerClientDiscount(null, 1L)); // global default
    }

    @Test
    void placeOrder_storeConfigFalse_forcesAcknowledgeForLowerClaim() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        order.setItems(List.of(item));

        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setAcceptLowerClientDiscount(false);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        DiscountMismatchException ex = assertThrows(DiscountMismatchException.class,
                () -> orderService.placeOrder(order));
        assertTrue(ex.getDetails().isProceedable());
    }

    @Test
    void placeOrder_acceptLowerClientDiscount_skipsAcknowledge() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        order.setAcceptLowerClientDiscount(true);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .couponCode("SAVE10")
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(5.0, item.getDiscountAmount(), 0.001);
        assertEquals(95.0, order.getTotalAmount(), 0.001);
        verify(repository, atLeastOnce()).save(any());
    }

    @Test
    void placeOrder_mismatchLowerDiscount_defaultTrue_placesWithoutAcknowledge() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        // acceptLowerClientDiscount omitted → uses app default true
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(5.0, item.getDiscountAmount(), 0.001);
    }

    @Test
    void placeOrder_mismatchLowerDiscount_explicitFalse_returnsOptions() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(5.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setTotalDiscount(5.0);
        order.setTotalAmount(95.0);
        order.setAcceptLowerClientDiscount(false);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        DiscountMismatchException ex = assertThrows(DiscountMismatchException.class,
                () -> orderService.placeOrder(order));
        assertTrue(ex.getDetails().isProceedable());
        assertEquals(DiscountMismatchDetails.REASON_CLIENT_LOWER, ex.getDetails().getReasonCode());
        assertEquals(2, ex.getDetails().getOptions().size());
    }

    @Test
    void placeOrder_acceptsMatchingClientDiscountClaims() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setDiscountAmount(10.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setCouponCode("SAVE10");
        order.setBillDiscount(0.0);
        order.setTotalDiscount(10.0);
        order.setTotalAmount(90.0);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(100.0));
        doReturn(PromotionApplyResult.builder()
                .subtotal(new BigDecimal("100"))
                .totalLineDiscount(new BigDecimal("10"))
                .billDiscount(BigDecimal.ZERO)
                .totalDiscount(new BigDecimal("10"))
                .payable(new BigDecimal("90"))
                .couponCode("SAVE10")
                .appliedPromotionIds(List.of(1L))
                .contributions(List.of(new PromotionApplyResult.Contribution(1L, List.of(new BigDecimal("10")), BigDecimal.ZERO)))
                .lineDiscounts(List.of(new BigDecimal("10")))
                .build()).when(promotionService).evaluateForOrder(any());
        OrderEntity saved = entity(1L, 1L);
        when(repository.save(any())).thenReturn(saved);
        when(orderItemRepository.save(any())).thenAnswer(inv -> {
            OrderItemEntity e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.placeOrder(order);
        assertEquals(10.0, item.getDiscountAmount(), 0.001);
        assertEquals(90.0, order.getTotalAmount(), 0.001);
        verify(promotionService).redeem(argThat(amounts -> amounts.size() == 1 && new BigDecimal("10").compareTo(amounts.get(1L)) == 0), eq(1L), any(), eq(1L));
    }

    @Test
    void placeOrder_failsWhenNoCatalogPrice() {
        OrderItem item = new OrderItem();
        item.setItemType(1L);
        item.setItemIId(10L);
        item.setQuantity(1);
        item.setPrice(50.0);
        Order order = new Order();
        order.setStoreId(1L);
        order.setItems(List.of(item));

        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.empty());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        assertThrows(IllegalArgumentException.class, () -> orderService.placeOrder(order));
    }

    @Test
    void updateOrder_notFoundAndSuccess() {
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.empty());
        assertNull(orderService.updateOrder(1L, new Order()));

        OrderEntity existing = entity(1L, 1L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenReturn(existing);
        doNothing().when(securityContextService).validateStoreAccess(1L);
        Order updated = new Order();
        updated.setStoreId(1L);
        assertNotNull(orderService.updateOrder(1L, updated));
    }

    @Test
    void cancelOrder_setsCancelledStatus() {
        OrderEntity created = entity(1L, 1L);
        created.setStatus("CREATED");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(created));
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);

        orderService.cancelOrder(1L);
        verify(repository).save(argThat(e -> "CANCELLED".equals(e.getStatus())));
        verify(promotionService).reverseRedemptions(1L);
    }

    @Test
    void completeOrder_setsCompletedStatus() {
        OrderEntity created = entity(2L, 1L);
        created.setStatus("CREATED");
        when(repository.findByIdForUpdate(2L)).thenReturn(Optional.of(created));
        when(orderItemRepository.findByOrder_Id(2L)).thenReturn(List.of());
        doNothing().when(securityContextService).validateStoreAccess(1L);
        when(securityContextService.hasPermission("order.update")).thenReturn(true);

        orderService.completeOrder(2L);
        verify(repository).save(argThat(e -> "COMPLETED".equals(e.getStatus())));
    }

    @Test
    void cashCompletionRequiresFullRecordedPaymentOnBothLifecycleRoutes() {
        OrderEntity order = cashOrderForReceipt();
        when(securityContextService.hasPermission("order.update")).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> orderService.completeOrder(1L));
        order.getPaymentInfo().setStatus("PAID");
        order.getPaymentInfo().setAmount(12.44);
        assertThrows(IllegalStateException.class, () -> orderService.updateOrderStatus(1L, "COMPLETED"));

        assertEquals("BLOCKED", order.getStatus());
        verifyNoInteractions(orderItemRepository, productLotService);
        verify(repository, never()).save(any());
    }

    @Test
    void cashierCanCompletePaidCashAndRetryWithoutReapplyingInventory() {
        OrderEntity order = cashOrderForReceipt();
        order.getPaymentInfo().setStatus("PAID");
        order.getPaymentInfo().setAmount(12.45);
        allowCashierCompletion();
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        orderService.completeOrder(1L);
        orderService.completeOrder(1L);

        assertEquals("COMPLETED", order.getStatus());
        verify(businessAuthorization, times(2)).requireAny(10L, "order.complete", "order.update");
        verify(orderItemRepository).findByOrder_Id(1L);
        verify(repository).save(order);
    }

    @Test
    void narrowCompletionPermissionDoesNotAuthorizeNonCashCompletion() {
        allowCashierCompletion();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(entity(1L, 1L)));

        assertThrows(AccessDeniedException.class, () -> orderService.completeOrder(1L));
        verifyNoInteractions(orderItemRepository);
    }

    @Test
    void cashierCanCompletePaidGatewayOrderAndCannotCompleteAnUnpaidOne() {
        OrderEntity order = entity(1L, 1L);
        order.setStatus("BLOCKED");
        PaymentInfoEntity tender = new PaymentInfoEntity();
        tender.setPaymentMethod("ONLINE");
        tender.setStatus("PENDING");
        order.setPaymentInfo(tender);
        order.setTotalAmount(new BigDecimal("12.45"));
        StoreEntity store = StoreEntity.builder().id(1L).business(BusinessEntity.builder().id(10L).build()).build();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        allowCashierCompletion();

        assertThrows(IllegalStateException.class, () -> orderService.completeOrder(1L));
        tender.setStatus("PAID");
        tender.setAmount(12.45);
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        orderService.completeOrder(1L);
        assertEquals("COMPLETED", order.getStatus());
    }

    @Test
    void targetBusinessCanDenyCashCompletionDespiteRequestPermission() {
        OrderEntity order = cashOrderForReceipt();
        allowCashierCompletion();
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization)
                .requireAny(10L, "order.complete", "order.update");

        assertThrows(AccessDeniedException.class, () -> orderService.completeOrder(1L));
        assertEquals("BLOCKED", order.getStatus());
        verifyNoInteractions(orderItemRepository);
    }

    private void allowCashierCompletion() {
        when(securityContextService.hasPermission(anyString()))
                .thenAnswer(call -> "order.complete".equals(call.getArgument(0)));
    }

    @Test
    void cancelOrder_invalidStatus() {
        OrderEntity entity = entity(1L, 1L);
        entity.setStatus("COMPLETED");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(entity));
        doNothing().when(securityContextService).validateStoreAccess(1L);
        assertThrows(IllegalStateException.class, () -> orderService.cancelOrder(1L));
    }

    @Test
    void releaseAllocations_recordsTransactions() {
        OrderEntity entity = entity(1L, 1L);
        entity.setStatus("CREATED");
        OrderItemEntity item = new OrderItemEntity();
        item.setId(10L);
        OrderAllocatedLotEntity alloc = new OrderAllocatedLotEntity();
        alloc.setProductLotId(5L);
        alloc.setAllocatedQuantity(3);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(entity));
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of(item));
        when(allocatedLotRepository.findByOrderItemIdIn(List.of(10L))).thenReturn(List.of(alloc));
        doNothing().when(securityContextService).validateStoreAccess(1L);
        when(securityContextService.hasPermission("order.update")).thenReturn(true);
        when(securityContextService.getCurrentUserId()).thenReturn(42L);

        orderService.completeOrder(1L);
        verify(productLotService, atLeastOnce()).recordTransaction(eq(5L), any(), eq(3), anyString(), anyString(), eq(42L));
    }

    @Test
    void deleteOrder_noOpWhenMissing() {
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.empty());
        orderService.deleteOrder(1L);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void deleteOrder_deniesForeignStore() {
        OrderEntity entity = entity(1L, 88L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(entity));
        doThrow(new AccessDeniedException("denied")).when(securityContextService).validateStoreAccess(88L);
        assertThrows(AccessDeniedException.class, () -> orderService.deleteOrder(1L));
    }

    @Test
    void placementStartsCashPendingAndReturnsPaymentState() {
        OrderItem item = new OrderItem();
        item.setItemType(3L);
        item.setItemIId(10L);
        item.setQuantity(2);
        PaymentInfo requestedPayment = new PaymentInfo();
        requestedPayment.setPaymentMethod("CASH");
        requestedPayment.setStatus("PAID");
        requestedPayment.setAmount(1.0);
        Order request = Order.builder().storeId(1L).items(List.of(item)).paymentInfo(requestedPayment).build();
        when(orderCatalogPriceResolver.resolveUnitPrice(eq(1L), any())).thenReturn(Optional.of(5.0));
        when(repository.save(any(OrderEntity.class))).thenAnswer(call -> {
            OrderEntity saved = call.getArgument(0);
            saved.setId(1L);
            return saved;
        });
        when(orderItemRepository.save(any(OrderItemEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        Order placed = orderService.placeOrder(request);

        assertEquals("ORDER_ACCEPTED", placed.getStatus());
        assertEquals(10.0, placed.getTotalAmount());
        assertEquals("PAYMENT_PENDING", placed.getPaymentInfo().getPaymentStatus());
        assertNull(placed.getPaymentInfo().getAmount());
    }

    @Test
    void recordsOnlyTheSavedTotalAndReturnsTheSameReceiptOnRetry() {
        OrderEntity order = cashOrderForReceipt();
        var recorded = orderService.recordCashReceipt(1L, 2000L);
        var repeated = orderService.recordCashReceipt(1L, 3000L);
        assertEquals(2000L, recorded.getPaymentInfo().getCashReceivedMinor());
        assertEquals(2000L, repeated.getPaymentInfo().getCashReceivedMinor());

        assertEquals("ORDER_ACCEPTED", recorded.getStatus());
        assertEquals("PAYMENT_COMPLETED", recorded.getPaymentInfo().getPaymentStatus());
        assertEquals(12.45, recorded.getPaymentInfo().getAmount());
        assertEquals(recorded.getPaymentInfo().getAmount(), repeated.getPaymentInfo().getAmount());
        assertEquals("PAYMENT_COMPLETED", order.getPaymentInfo().getStatus());
        verify(businessAuthorization, times(2)).requireAny(10L, "payment.create");
    }

    @Test
    void cashReceiptRejectsInsufficientCashAndTerminalOrders() {
        OrderEntity order = cashOrderForReceipt();
        assertThrows(IllegalArgumentException.class, () -> orderService.recordCashReceipt(1L, 1244L));
        order.setStatus("COMPLETED");
        assertThrows(IllegalStateException.class, () -> orderService.recordCashReceipt(1L, 1245L));
        order.setStatus("CANCELLED");
        assertThrows(IllegalStateException.class, () -> orderService.recordCashReceipt(1L, 1245L));
        assertEquals("PENDING", order.getPaymentInfo().getStatus());
        assertNull(order.getPaymentInfo().getAmount());
    }

    @Test
    void legacyCashPayableUsesMinorUnitRounding() {
        OrderEntity order = cashOrderForReceipt();
        order.setTotalAmount(new BigDecimal("12.454"));

        assertEquals(12.45, orderService.recordCashReceipt(1L, 1245L).getPaymentInfo().getAmount());
    }

    @Test
    void cashReceiptRequiresPaymentPermissionInTheOrdersBusiness() {
        OrderEntity order = cashOrderForReceipt();
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).requireAny(10L, "payment.create");

        assertThrows(AccessDeniedException.class, () -> orderService.recordCashReceipt(1L, 1245L));
        assertEquals("PENDING", order.getPaymentInfo().getStatus());
    }

    @Test
    void bookingCashReceiptUsesBookingPermissionAndLeavesPosReceiptOnPaymentCreate() {
        OrderEntity order = cashOrderForReceipt();

        var recorded = orderService.recordBookingCashReceipt(1L, 1245L);

        assertEquals("PAYMENT_COMPLETED", recorded.getPaymentInfo().getPaymentStatus());
        verify(businessAuthorization).requireAny(10L, "booking.create", "booking.update", "payment.create");
        verify(businessAuthorization, never()).requireAny(10L, "payment.create");
    }

    @Test
    void bookingUpdateCanCompleteAPaidBookingOrderWithoutOrderComplete() {
        OrderEntity order = cashOrderForReceipt();
        order.getPaymentInfo().setStatus("PAID");
        order.getPaymentInfo().setAmount(12.45);
        when(securityContextService.hasPermission(anyString()))
                .thenAnswer(call -> "booking.update".equals(call.getArgument(0)));
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        assertThrows(AccessDeniedException.class, () -> orderService.completeOrder(1L));

        orderService.completeBookingOrder(1L);

        assertEquals("COMPLETED", order.getStatus());
        verify(businessAuthorization).requireAny(10L, "booking.update", "order.complete", "order.update");
    }

    @Test
    void bookingUpdateCanRefundAPaidUnfinishedBookingOrder() {
        OrderEntity order = cashOrderForReceipt();
        order.getPaymentInfo().setStatus("PAID");
        order.getPaymentInfo().setAmount(12.45);
        order.getPaymentInfo().setCashReceivedMinor(1245L);
        when(securityContextService.getCurrentUserId()).thenReturn(42L);
        when(orderItemRepository.findByOrder_Id(1L)).thenReturn(List.of());

        orderService.refundBookingCash(1L);

        assertEquals("CANCELLED", order.getStatus());
        assertEquals("PAYMENT_REFUNDED", order.getPaymentInfo().getStatus());
        verify(businessAuthorization).requireAny(10L, "booking.update", "booking.delete", "order.refund");
    }

    @Test
    void genericUpdatePreservesCashPayableAndTender() {
        OrderEntity order = pendingCashOrder();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        PaymentInfo requested = new PaymentInfo();
        requested.setPaymentMethod("CARD");
        requested.setStatus("PAID");
        Order update = Order.builder().totalAmount(0.01).paymentInfo(requested).notes("Updated").build();

        Order updated = orderService.updateOrder(1L, update);

        assertEquals("Updated", updated.getNotes());
        assertEquals(12.45, updated.getTotalAmount());
        assertEquals("CASH", updated.getPaymentInfo().getPaymentMethod());
        assertEquals("PAYMENT_PENDING", updated.getPaymentInfo().getPaymentStatus());
    }

    @Test
    void paidCashOrderCannotBeCancelledOrDeleted() {
        OrderEntity order = pendingCashOrder();
        order.getPaymentInfo().setStatus("PAID");
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> orderService.cancelOrder(1L));
        assertThrows(IllegalStateException.class, () -> orderService.deleteOrder(1L));
        verifyNoInteractions(orderItemRepository, productLotService);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void refundPickupReturnsOnlyTheSaleTotalAndPreservesTender() {
        var order = cashOrderForReceipt();
        order.setCustomerPickup(true);
        when(securityContextService.getCurrentUserId()).thenReturn(9L);
        orderService.recordCashReceipt(1L, 2000L);
        orderService.refundPickup(1L);
        verify(businessAuthorization).require(10L, "order.refund");
        assertEquals("CANCELLED", order.getStatus());
        assertEquals("PAYMENT_REFUNDED", order.getPaymentInfo().getStatus());
        assertEquals(2000L, order.getPaymentInfo().getCashReceivedMinor());
        assertEquals(1245L, order.getCashRefundedMinor());
        assertEquals(9L, order.getCashRefundedBy());
        assertNotNull(order.getCashRefundedAt());
        assertThrows(IllegalStateException.class, () -> orderService.refundPickup(1L));
        assertThrows(IllegalStateException.class, () -> orderService.deleteOrder(1L));
        verify(promotionService).reverseRedemptions(1L);
    }

    @Test
    void refundRequiresPaidUncollectedPickupAndTargetBusinessPermission() {
        var order = cashOrderForReceipt();
        when(securityContextService.getCurrentUserId()).thenReturn(9L);
        order.setCustomerPickup(true);
        assertThrows(IllegalStateException.class, () -> orderService.refundPickup(1L));
        orderService.recordCashReceipt(1L, 1245L);
        order.setCustomerPickup(false);
        order.setNotes("Customer pickup");
        assertThrows(IllegalStateException.class, () -> orderService.refundPickup(1L));
        order.setCustomerPickup(true);
        order.setStatus("COMPLETED");
        assertThrows(IllegalStateException.class, () -> orderService.refundPickup(1L));
        order.setStatus("BLOCKED");
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).require(10L, "order.refund");
        assertThrows(AccessDeniedException.class, () -> orderService.refundPickup(1L));
        assertEquals("PAYMENT_COMPLETED", order.getPaymentInfo().getStatus());
        verify(promotionService, never()).reverseRedemptions(anyLong());
    }

    @Test
    void refundDeliveryReturnsCashBeforeDispatchAndRejectsOrdersAlreadyOut() {
        var order = cashOrderForReceipt();
        order.setStatus("ORDER_ACCEPTED");
        order.setDeliveryInfo(new biz.craftline.server.feature.ordermanagement.infra.entity.DeliveryInfoEntity());
        when(securityContextService.getCurrentUserId()).thenReturn(9L);
        orderService.recordCashReceipt(1L, 1245L);
        orderService.refundDelivery(1L);
        verify(businessAuthorization).require(10L, "order.refund");
        assertEquals("CANCELLED", order.getStatus());
        assertEquals("PAYMENT_REFUNDED", order.getPaymentInfo().getStatus());
        assertEquals(1245L, order.getCashRefundedMinor());
        order.setStatus("OUT_FOR_DELIVERY");
        order.setCashRefundedAt(null);
        order.getPaymentInfo().setStatus("PAYMENT_COMPLETED");
        assertThrows(IllegalStateException.class, () -> orderService.refundDelivery(1L));
    }

    private OrderEntity cashOrderForReceipt() {
        OrderEntity order = pendingCashOrder();
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(storeRepository.findById(1L)).thenReturn(Optional.of(StoreEntity.builder()
                .business(BusinessEntity.builder().id(10L).build()).build()));
        return order;
    }

    private OrderEntity pendingCashOrder() {
        OrderEntity order = entity(1L, 1L);
        order.setStatus("BLOCKED");
        order.setTotalAmount(new BigDecimal("12.45"));
        PaymentInfoEntity payment = new PaymentInfoEntity();
        payment.setPaymentMethod("CASH");
        payment.setStatus("PENDING");
        order.setPaymentInfo(payment);
        return order;
    }

    private static OrderEntity entity(long id, long storeId) {
        OrderEntity e = new OrderEntity();
        e.setId(id);
        e.setStoreId(storeId);
        e.setTotalAmount(BigDecimal.TEN);
        e.setOrderDate(LocalDateTime.now());
        e.setStatus("CREATED");
        return e;
    }
}
