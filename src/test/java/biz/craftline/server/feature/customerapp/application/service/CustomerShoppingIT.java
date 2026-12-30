package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.feature.customerapp.api.dto.CustomerBookingRequest;
import biz.craftline.server.feature.ordermanagement.application.service.CustomerPickupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.AfterEach;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;


@EnabledIfEnvironmentVariable(named = "CUSTOMER_SHOP_IT", matches = "true")
@SpringBootTest(properties = {"spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/clapp_customer_shop_test?stringtype=unspecified",
        "app.seed.enabled=false", "spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate"})
@ActiveProfiles("dev")
@Transactional
class CustomerShoppingIT {
    @Autowired JdbcTemplate db;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired CustomerCatalog catalog;
    @Autowired CustomerPickupService pickup;
    @Autowired CustomerAppService app;
    @Autowired OrderService staff;

    @AfterEach
    void resetScope() {
        UserScopeContextHolder.clear();
    }

    private void customer(long id) {
        UserScopeContextHolder.set(UserScopeContext.builder().userId(id).roles(List.of("CUSTOMER"))
                .accessibleStoreIds(List.of()).accessibleBusinessIds(List.of())
                .permissions(java.util.Set.of("booking.read", "booking.create", "order.read", "order.create",
                        "customer.preferences", "customer.read")).build());
    }

    @Test
    void purchaseWishlistAndBothVisitsArePrivate() {
        assertEquals("clapp_customer_shop_test", db.queryForObject("select database()", String.class));
        db.update("insert into business_type(id,business_name,status) values(8801,'Test',1)");
        db.update("insert into business(id,business_name,status) values(8801,'Shop',1)");
        db.update("insert into store(id,business_id,store_name,status,country_code) values(8801,8801,'West',1,'IN')");
        db.update("insert into customers(id,first_name,user_id,business_id,store_id,status,phone,loyalty_points,total_orders) values(8801,'Test',8801,8801,8801,1,'1234567890',0,0)");
        db.update("insert into business_product(id,name,business_type,business_id,amount,status) values(8801,'Comb',8801,8801,100,1)");
        db.update("insert into store_offered_product(id,alias_name,business_product_id,business_id,store_id,status) values(8801,'Comb',8801,8801,8801,1)");
        db.update("insert into product_lot(id,product_id,store_id,quantity,active,blocked,sold,unit_price) values(8801,8801,8801,5,1,0,0,30)");
        db.update("insert into store_inventory(product_id,store_id,available,total_quantity,blocked,damaged,sold) values(8801,8801,5,5,0,0,0)");
        db.update("insert into business_service(id,business_type,business_id,service_name,amount,duration,status,visit_location) values(8801,8801,8801,'Cut',200,45,1,'BOTH')");
        db.update("insert into store_offered_service(id,business_service_id,business_id,store_id,alias_name,status,visit_location) values(8801,8801,8801,8801,'Cut',1,'BOTH')");
        customer(8801L);
        assertEquals(2, catalog.shop().offers().size());
        var key = new CustomerCatalog.Key(8801L,"PRODUCT",8801L);
        catalog.wishlist(key, true);
        assertEquals(1, catalog.shop().offers().stream().filter(CustomerCatalog.Offer::saved).count());
        catalog.wishlist(key, false);
        assertFalse(catalog.shop().offers().stream().anyMatch(CustomerCatalog.Offer::saved));
        var request = new CustomerPickupService.Request(8801L,8801L,2, BigDecimal.valueOf(100),"INR");
        var result = pickup.place(request);
        assertEquals(200.0, result.total());
        em.flush();
        em.clear();
        var purchase = catalog.shop().purchases().get(0);
        assertEquals("PENDING", purchase.payment());
        assertTrue(purchase.pickup());
        assertEquals(2, purchase.lines().get(0).quantity());
        assertEquals(2, db.queryForObject("select blocked from product_lot where id=8801", Integer.class));
        for (String location : List.of("STORE", "HOME")) {
            var visit = new CustomerBookingRequest();
            visit.setStoreId(8801L);
            visit.setServiceIds(List.of(8801L));
            visit.setAppointmentDate(LocalDate.now().plusDays(2).toString());
            visit.setAppointmentTime(location.equals("HOME") ? "11:00" : "09:00");
            visit.setLocationType(location);
            if (location.equals("HOME")) visit.setAddress("10 Test Street");
            var booked = app.book(visit);
            assertEquals(location, booked.getLocationType());
            assertEquals(45, booked.getDurationMinutes());
        }
        assertEquals(2, app.home().getBookings().size());
        UserScopeContextHolder.set(UserScopeContext.builder().userId(8803L).unrestricted(true).build());
        staff.recordCashReceipt(result.id(), 20000);
        staff.completeOrder(result.id());
        em.flush();
        em.clear();
        customer(8801L);
        var collected = catalog.shop().purchases().get(0);
        assertEquals("PAID", collected.payment());
        assertEquals("COMPLETED", collected.status());
        assertEquals(2, db.queryForObject("select sold from product_lot where id=8801", Integer.class));
        assertEquals(0, db.queryForObject("select blocked from product_lot where id=8801", Integer.class));
        customer(8802L);
        assertTrue(catalog.shop().offers().isEmpty());
        assertTrue(catalog.shop().purchases().isEmpty());
        assertTrue(app.home().getBookings().isEmpty());
        assertThrows(AccessDeniedException.class, () -> pickup.place(request));
    }
}
