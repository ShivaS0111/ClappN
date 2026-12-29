package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.infra.entity.*;
import biz.craftline.server.feature.businessstore.infra.repository.*;
import biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.capability.CapabilityEngine;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.ordermanagement.application.service.OrderCatalogPriceResolver;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CustomerServiceDiscoveryTest {
    private final CapabilityEngine capabilities = mock(CapabilityEngine.class);
    private final SecurityContextService auth = mock(SecurityContextService.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final StoreRepository stores = mock(StoreRepository.class);
    private final ServicesOfferedByStoreRepository services = mock(ServicesOfferedByStoreRepository.class);
    private final BusinessServicesJpaRepository masters = mock(BusinessServicesJpaRepository.class);
    private final OrderCatalogPriceResolver prices = mock(OrderCatalogPriceResolver.class);
    private final CustomerCatalog catalog = new CustomerCatalog(capabilities, auth, customers, stores,
            mock(ProductsOfferedByStoreRepository.class), services, mock(BusinessProductJpaRepository.class),
            masters, prices, mock(ProductSellingPriceResolver.class), mock(ProductLotRepository.class), mock(OrderRepository.class), mock(JdbcTemplate.class),
            mock(biz.craftline.server.feature.ordermanagement.application.service.DeliveryRules.class));
    private final ServiceCoverage.Search hyderabad = new ServiceCoverage.Search("Hyderabad", null, null, null, null);
    private StoreOfferedServiceEntity covered;

    private StoreEntity store(long id) {
        var business = BusinessEntity.builder().id(id).businessName("Business " + id).status(1).build();
        var store = StoreEntity.builder().id(id).storeName("Store " + id).status(1).business(business).build();
        when(stores.findById(id)).thenReturn(Optional.of(store));
        return store;
    }

    private StoreOfferedServiceEntity service(long id, ServiceCoverage coverage) {
        var master = new BusinessServiceEntity();
        master.setId(id);
        master.setServiceName("Service " + id);
        master.setStatus(1);
        master.setBusinessId(2L);
        master.setDuration(30L);
        master.setCoverage(coverage);
        when(masters.findById(id)).thenReturn(Optional.of(master));
        var offering = StoreOfferedServiceEntity.builder().id(id).storeId(2L).businessId(2L).businessServiceId(id).status(1).build();
        when(services.findById(id)).thenReturn(Optional.of(offering));
        return offering;
    }

    @BeforeEach
    void setUp() {
        when(auth.getCurrentUserId()).thenReturn(9L);
        when(capabilities.store(anyLong())).thenReturn(new CapabilityEngine.Policy(Map.of()));
        when(prices.resolvePreviewUnitPrice(anyLong(), any())).thenReturn(Optional.of(100.0));
        var home = store(1L);
        var other = store(2L);
        when(stores.findAll()).thenReturn(List.of(home, other));
        when(customers.findByUserId(9L)).thenReturn(List.of(
                CustomerEntity.builder().id(5L).userId(9L).storeId(1L).businessId(1L).firstName("Sam").status(1).build()));
        when(customers.save(any())).thenAnswer(call -> call.getArgument(0));
        covered = service(10L, new ServiceCoverage("CITY", "Hyderabad", List.of(), null, null, null));
        var hidden = service(11L, null);
        when(services.findByStoreId(2L)).thenReturn(Optional.of(List.of(covered, hidden)));
    }

    @Test
    void onlyCoveredServicesFromOtherStoresAreListed() {
        assertTrue(catalog.shop().offers().isEmpty());
        var offers = catalog.shop(hyderabad).offers();
        assertEquals(1, offers.size());
        assertEquals(10L, offers.get(0).key().id());
        assertFalse(offers.get(0).linked());
        assertEquals("Hyderabad", offers.get(0).coverage());
        assertTrue(catalog.shop(new ServiceCoverage.Search("Chennai", null, null, null, null)).offers().isEmpty());
    }

    @Test
    void servicesReportWhetherCustomersMayChooseAnEmployee() {
        assertFalse(catalog.shop(hyderabad).offers().get(0).chooseEmployee());
        stores.findById(2L).orElseThrow().setCustomerMayChooseEmployee(true);
        assertTrue(catalog.shop(hyderabad).offers().get(0).chooseEmployee());
    }

    @Test
    void storeOverrideCanHideACoveredService() {
        covered.setCoverage(new ServiceCoverage("LINKED", null, List.of(), null, null, null));
        assertTrue(catalog.shop(hyderabad).offers().isEmpty());
        assertThrows(AccessDeniedException.class, () -> catalog.requireDiscoverableService(2L, 10L));
    }

    @Test
    void bookingACoveredServiceLinksTheCustomer() {
        assertThrows(IllegalArgumentException.class, () -> catalog.requireServiceCustomer(2L, 10L, null));
        assertThrows(AccessDeniedException.class, () -> catalog.requireServiceCustomer(2L, 11L, hyderabad));
        verify(customers, never()).save(any());
        var link = catalog.requireServiceCustomer(2L, 10L, hyderabad);
        assertEquals(2L, link.customer().getStoreId());
        assertEquals(9L, link.customer().getUserId());
        assertEquals("Sam", link.customer().getFirstName());
    }
}
