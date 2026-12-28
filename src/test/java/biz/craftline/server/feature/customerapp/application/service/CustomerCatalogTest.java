package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class CustomerCatalogTest {
    @Test
    void activeAndLegacyCategoriesReachTheStorefrontWithoutDuplicates() {
        var active = new biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity();
        active.setName(" Hair care ");
        active.setStatus(1);
        var hidden = new biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity();
        hidden.setName("Hidden");
        hidden.setStatus(0);
        var legacy = new biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity();
        legacy.setName("Accessories");
        legacy.setStatus(null);
        assertEquals(java.util.List.of("Accessories", "Hair care"),
                CustomerCatalog.categories(java.util.List.of(active, legacy, hidden, active)));
    }

    @Test
    void onlineVisitStaysVisibleWhenHomeVisitsAreOff() {
        assertEquals("ONLINE", CustomerCatalog.catalogVisit("ONLINE", false));
        assertEquals("STORE", CustomerCatalog.catalogVisit("BOTH", false));
        assertEquals("BOTH", CustomerCatalog.catalogVisit("BOTH", true));
    }

    @Test
    void bookingDayMatchesTheLocalSchedulingCalendar() {
        var day = LocalDate.of(2026, 12, 30);
        var dto = new biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO();
        assertNull(dto.getAppointmentDay());
        dto.setAppointmentDate(java.util.Date.from(day.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        assertEquals("2026-12-30", dto.getAppointmentDay());
    }

    @Test
    void explicitStoreTakesPrecedenceAndBusinessMustMatch() {
        var business = new BusinessEntity();
        business.setId(10L);
        var store = new StoreEntity();
        store.setId(7L);
        store.setBusiness(business);
        var customer = new CustomerEntity();
        assertFalse(CustomerCatalog.matches(customer, store));
        customer.setBusinessId(10L);
        assertTrue(CustomerCatalog.matches(customer, store));
        customer.setStoreId(8L);
        assertFalse(CustomerCatalog.matches(customer, store));
        customer.setStoreId(7L);
        assertTrue(CustomerCatalog.matches(customer, store));
        customer.setBusinessId(11L);
        assertFalse(CustomerCatalog.matches(customer, store));
    }

    @Test
    void appointmentsUseEntireDurationAndCannotWrapMidnight() {
        LocalDate day = LocalDate.now().plusDays(1);
        CustomerAppService.checkTime(day, LocalTime.of(17, 0), 60);
        assertThrows(IllegalArgumentException.class, () -> CustomerAppService.checkTime(day, LocalTime.of(17, 30), 60));
        assertThrows(IllegalArgumentException.class, () -> CustomerAppService.checkTime(day, LocalTime.of(23, 30), 120));
        assertThrows(IllegalArgumentException.class, () -> CustomerAppService.checkTime(day.minusDays(2), LocalTime.NOON, 30));
    }
}
