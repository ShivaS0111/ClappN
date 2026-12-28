package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.config.security.UserScopeResolver;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.feature.couponmanagement.infra.repository.PromotionRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerRelationshipServiceTest {
    private final SecurityContextService auth = mock(SecurityContextService.class);
    private final UserScopeResolver scopes = mock(UserScopeResolver.class);
    private final CustomerCatalog catalog = mock(CustomerCatalog.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final RelationshipActivity activity = mock(RelationshipActivity.class);
    private final CustomerRelationshipService service = new CustomerRelationshipService(auth, scopes, catalog,
            customers, stores, orders, mock(BookingDetailsRepository.class), mock(PromotionRepository.class),
            mock(PromotionService.class), mock(JdbcTemplate.class), activity);

    private final StoreEntity first = store(1L, 10L);
    private final StoreEntity second = store(2L, 20L);
    private final StoreEntity third = store(3L, 30L);
    private final CustomerEntity a = customer(100L, first);
    private final CustomerEntity b = customer(200L, second);
    private final CustomerEntity c = customer(300L, third);

    @BeforeEach
    void setUp() {
        when(customers.findByUserId(7L)).thenReturn(List.of(a, b, c));
        when(orders.findByCustomerId(100L)).thenReturn(List.of(order(1L, 1L)));
        when(orders.findByCustomerId(200L)).thenReturn(List.of(order(2L, 2L)));
        when(orders.findByCustomerId(300L)).thenReturn(List.of(order(3L, 3L)));
        UserScopeContextHolder.set(scope(10L, 1L, "BUSINESS_OWNER"));
        when(scopes.resolve("staff@test", null, 20L)).thenReturn(scope(20L, 2L, "BUSINESS_OWNER"));
        when(scopes.resolve("staff@test", null, 30L)).thenReturn(scope(30L, 3L, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        UserScopeContextHolder.clear();
    }

    @Test
    void vendorSeesOnlyBusinessesWhereTheyWork() {
        var overview = service.forVendor(100L);
        assertEquals(List.of(1L, 2L), overview.places().stream().map(CustomerRelationshipService.Place::storeId).toList());
        assertEquals(2, overview.orders().size());
        assertTrue(overview.places().get(0).canIssueCoupon());
        assertFalse(overview.places().get(1).canIssueCoupon());
        assertThrows(AccessDeniedException.class, () -> service.forVendor(300L));
        assertThrows(AccessDeniedException.class, () -> service.vendorMessage(100L,
                new CustomerRelationshipService.MessageInput(3L, "hello")));
    }

    @Test
    void vendorCanOnlyMarkMessagesReadInTheirStores() {
        assertEquals(0, service.vendorRead(100L, new CustomerRelationshipService.ReadInput(2L, 9L)));
        assertThrows(AccessDeniedException.class, () -> service.vendorRead(100L,
                new CustomerRelationshipService.ReadInput(3L, 9L)));
        assertThrows(IllegalArgumentException.class, () -> service.vendorRead(100L,
                new CustomerRelationshipService.ReadInput(1L, null)));
    }

    @Test
    void customerSeesOnlyTheChosenSeller() {
        when(auth.getCurrentUserId()).thenReturn(7L);
        when(catalog.requireLink(2L)).thenReturn(new CustomerCatalog.Link(b, second));
        var overview = service.forCustomer(2L);
        assertEquals(List.of(2L), overview.orders().stream().map(CustomerRelationshipService.OrderRow::id).toList());
        assertFalse(overview.places().get(0).canIssueCoupon());
        assertThrows(AccessDeniedException.class, () -> service.rate(2L,
                new CustomerRelationshipService.RatingInput("PRODUCT", 55L, 4, null)));
    }

    @Test
    void subscriptionsNeedReadAccessForStaff() {
        assertNull(service.forVendor(100L).subscriptions());
        verify(activity, never()).subscriptions(any(), any());
        when(auth.getCurrentUserId()).thenReturn(7L);
        when(catalog.requireLink(2L)).thenReturn(new CustomerCatalog.Link(b, second));
        service.forCustomer(2L);
        verify(activity).subscriptions(java.util.Map.of(200L, Set.of(2L)), 7L);
    }

    private static UserScopeContext scope(Long business, Long store, String role) {
        return UserScopeContext.builder().userId(1L).email("staff@test").roles(List.of(role))
                .permissions(Set.of("customer.read", "order.read", "customer.update", "coupon.create"))
                .accessibleBusinessIds(List.of(10L, 20L, 30L)).accessibleStoreIds(List.of(1L, 2L, 3L))
                .effectiveBusinessIds(List.of(business)).workspaceStoreIds(List.of(store))
                .effectiveStoreIds(List.of(store)).activeBusinessId(business).build();
    }

    private StoreEntity store(Long id, Long businessId) {
        var business = new BusinessEntity();
        business.setId(businessId);
        business.setBusinessName("Business " + businessId);
        var store = new StoreEntity();
        store.setId(id);
        store.setStoreName("Store " + id);
        store.setCountryCode("IN");
        store.setBusiness(business);
        when(stores.findById(id)).thenReturn(Optional.of(store));
        return store;
    }

    private CustomerEntity customer(Long id, StoreEntity store) {
        var customer = new CustomerEntity();
        customer.setId(id);
        customer.setFirstName("Asha");
        customer.setUserId(7L);
        customer.setStatus(1);
        customer.setStoreId(store.getId());
        customer.setBusinessId(store.getBusiness().getId());
        when(customers.findById(id)).thenReturn(Optional.of(customer));
        return customer;
    }

    private static OrderEntity order(Long id, Long storeId) {
        var order = new OrderEntity();
        order.setId(id);
        order.setStoreId(storeId);
        order.setStatus("COMPLETED");
        order.setOrderDate(LocalDateTime.now());
        order.setTotalAmount(BigDecimal.TEN);
        order.setItems(List.of());
        return order;
    }
}
