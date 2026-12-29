package biz.craftline.server.feature.capability;

import biz.craftline.server.config.security.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.security.access.AccessDeniedException;

import java.util.*;
import static biz.craftline.server.feature.capability.Capability.*;
import static biz.craftline.server.feature.capability.CapabilityController.Level.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CapabilityEngineTest {
    EmbeddedDatabase db;
    JdbcTemplate jdbc;
    CapabilityEngine engine;
    CapabilityController api;
    UserScopeContext owner;
    CapabilityController.Change off = new CapabilityController.Change("SET",0);
    CapabilityController.Change on = new CapabilityController.Change("SET",1);

    @BeforeEach void setup() {
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE business(id BIGINT PRIMARY KEY)");
        jdbc.execute("CREATE TABLE business_type(id BIGINT PRIMARY KEY,business_name VARCHAR)");
        jdbc.execute("CREATE TABLE store(id BIGINT PRIMARY KEY,business_id BIGINT,business_type BIGINT,status INT)");
        jdbc.execute("CREATE TABLE audit_event(actor_user_id BIGINT,business_id BIGINT,store_id BIGINT,action VARCHAR,resource_type VARCHAR,resource_id VARCHAR,outcome VARCHAR,detail VARCHAR)");
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
            new org.springframework.core.io.ClassPathResource("db/migration/V56__capability_settings.sql")).execute(db);
        jdbc.execute("INSERT INTO business VALUES(1),(2)");
        jdbc.execute("INSERT INTO business_type VALUES(5,'Salon'),(6,'Retail')");
        jdbc.execute("INSERT INTO store VALUES(10,1,5,1),(11,1,6,1),(20,2,5,1),(21,2,NULL,1)");
        engine = new CapabilityEngine(jdbc);
        api = new CapabilityController(engine,jdbc,mock(SecurityContextService.class));
        owner = UserScopeContext.builder().userId(1L).roles(List.of("BUSINESS_OWNER"))
                .permissions(Set.of("business.update")).activeBusinessId(1L).activeStoreId(10L)
                .businessWideStoreBusinessIds(Set.of(1L)).effectiveBusinessIds(List.of(1L))
                .workspaceStoreIds(List.of(10L,11L)).build();
        UserScopeContextHolder.set(owner);
    }

    @AfterEach void close() {
        UserScopeContextHolder.clear();
        db.shutdown();
    }

    @Test void inheritanceAndReset() {
        assertTrue(engine.disabledPaths(owner).isEmpty());
        UserScopeContextHolder.set(UserScopeContext.builder().unrestricted(true).build());
        api.save(TYPE,5L,BOOKINGS,off);
        UserScopeContextHolder.set(owner);
        assertEquals(List.of("/bookings","/home-visits"), engine.disabledPaths(owner));
        assertTrue(engine.store(11L).enabled(BOOKINGS));
        assertTrue(engine.store(21L).enabled(BOOKINGS));
        assertThrows(AccessDeniedException.class, () -> engine.checkBooking(10L,"HOME",30));
        api.save(BUSINESS,1L,BOOKINGS,on);
        assertFalse(engine.store(20L).enabled(BOOKINGS));
        assertTrue(engine.store(10L).enabled(BOOKINGS));
        api.save(STORE,10L,BOOKINGS,off);
        assertEquals(1,api.settings(STORE,10L).stream().filter(e -> e.key()==BOOKINGS).findFirst().orElseThrow().inherited());
        assertFalse(engine.store(10L).enabled(BOOKINGS));
        api.save(STORE,10L,BOOKINGS,new CapabilityController.Change("INHERIT",null));
        assertTrue(engine.store(10L).enabled(BOOKINGS));
        assertEquals(4,jdbc.queryForObject("SELECT count(*) FROM audit_event",Integer.class));
    }

    @Test void rejectsScopeEscalationAndInvalidValues() {
        assertThrows(AccessDeniedException.class, () -> api.save(TYPE,5L,POS,off));
        assertThrows(AccessDeniedException.class, () -> api.save(BUSINESS,2L,POS,off));
        assertThrows(AccessDeniedException.class, () -> api.save(STORE,11L,POS,off));
        assertThrows(AccessDeniedException.class, () -> api.save(STORE,20L,POS,off));
        assertThrows(IllegalArgumentException.class, () -> api.save(STORE,10L,POS,new CapabilityController.Change("SET",2)));
        UserScopeContextHolder.set(UserScopeContext.builder().activeBusinessId(1L).permissions(Set.of("business.update")).build());
        assertThrows(AccessDeniedException.class, () -> api.save(BUSINESS,1L,POS,on));
        assertTrue(engine.store(10L).enabled(POS));
    }

    @Test void everyToggleCanBeRestrictedWithoutChangingSiblings() {
        for (Capability key : Capability.values()) {
            if (key.maximum != 1) continue;
            api.save(STORE,10L,key,off);
            assertThrows(AccessDeniedException.class, () -> engine.require(10L,key));
            assertTrue(engine.disabledPaths(owner).containsAll(key.paths));
            if (key.platformDefault == 1) engine.require(11L,key);
            else assertFalse(engine.store(11L).enabled(key));
            api.save(STORE,10L,key,new CapabilityController.Change("INHERIT",null));
            if (key.platformDefault == 1) engine.require(10L,key);
            else assertFalse(engine.store(10L).enabled(key));
        }
    }

    @Test void addOnsArePairedScopedAndRetainedWhileDisabled() {
        jdbc.execute("CREATE TABLE business_service(id BIGINT, duration BIGINT)");
        jdbc.execute("INSERT INTO business_service VALUES(30,45),(40,20)");
        jdbc.execute("CREATE TABLE store_offered_service(id BIGINT, store_id BIGINT, alias_name VARCHAR(64), status INT, business_service_id BIGINT)");
        jdbc.execute("INSERT INTO store_offered_service VALUES(3,10,'Cut',1,30),(4,10,'Wash',1,40),(5,11,'Style',1,30)");
        jdbc.execute("CREATE TABLE service_add_on(store_id BIGINT,parent_id BIGINT,extra_id BIGINT,price DECIMAL(12,2))");
        jdbc.execute("INSERT INTO service_add_on VALUES(10,3,4,75)");
        var staff = new biz.craftline.server.feature.sharedops.StaffAvailabilityService(
                new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc),
                mock(SecurityContextService.class), engine);
        var base = java.util.List.of(3L);
        var extra = java.util.List.of(4L);
        assertEquals(75, staff.addOnPrices(10L, base, extra).get(4L).intValue());
        assertThrows(IllegalArgumentException.class, () -> staff.addOnPrices(10L, base, java.util.List.of(4L,4L)));
        assertThrows(IllegalArgumentException.class, () -> staff.addOnPrices(11L, base, extra));
        assertThrows(IllegalArgumentException.class, () -> staff.saveAddOn(10L,3,5,java.math.BigDecimal.TEN,false));
        api.save(STORE,10L,SERVICE_ADD_ONS,off);
        assertTrue(staff.storeAddOns(10L).isEmpty());
        assertThrows(AccessDeniedException.class, () -> staff.addOnPrices(10L, base, extra));
        assertThrows(AccessDeniedException.class, () -> staff.saveAddOn(10L,3,4,null,true));
        api.save(STORE,10L,SERVICE_ADD_ONS,new CapabilityController.Change("INHERIT",null));
        assertEquals(1, staff.storeAddOns(10L).size());
        assertEquals(45, staff.storeAddOns(10L).get(0).parentMinutes());
        assertEquals(20, staff.storeAddOns(10L).get(0).minutes());
        assertEquals(45, staff.paidMinutes(10L, 3L, java.util.List.of(4L), 45));
        api.save(STORE,10L,ADD_ON_EXTENDS_DURATION,on);
        assertEquals(65, staff.paidMinutes(10L, 3L, java.util.List.of(4L), 45));
        api.save(STORE,10L,ADD_ON_EXTENDS_DURATION,new CapabilityController.Change("INHERIT",null));
        jdbc.execute("UPDATE store_offered_service SET status=0 WHERE id=4");
        assertTrue(staff.storeAddOns(10L).isEmpty());
    }

    @Test void addOnDurationStaysOffUntilAStoreEnablesExtension() {
        assertFalse(engine.store(10L).enabled(ADD_ON_EXTENDS_DURATION));
        api.save(STORE,10L,ADD_ON_EXTENDS_DURATION,on);
        assertTrue(engine.store(10L).enabled(ADD_ON_EXTENDS_DURATION));
        assertFalse(engine.store(11L).enabled(ADD_ON_EXTENDS_DURATION));
    }

    @Test void disabledProfessionalPricesAreHiddenAndRetained() {
        jdbc.execute("CREATE TABLE employee_service_price(store_id BIGINT,membership_id BIGINT,store_service_id BIGINT,price DECIMAL(10,2))");
        jdbc.execute("INSERT INTO employee_service_price VALUES(10,7,3,450)");
        var staff = new biz.craftline.server.feature.sharedops.StaffAvailabilityService(
                new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(jdbc),
                mock(SecurityContextService.class), engine);
        assertEquals(450, staff.pricesForStaff(10L,7L).get(3L).intValue());
        api.save(BUSINESS,1L,PROFESSIONAL_PRICING,off);
        assertTrue(engine.disabledCapabilities(owner).contains(PROFESSIONAL_PRICING));
        assertTrue(staff.prices(10L).isEmpty());
        assertTrue(staff.pricesForService(10L,3L).isEmpty());
        assertTrue(staff.pricesForStaff(10L,7L).isEmpty());
        assertThrows(AccessDeniedException.class, () -> staff.savePrice(10L,7L,3L,null));
        assertThrows(AccessDeniedException.class, () -> staff.savePrice(10L,7L,3L,java.math.BigDecimal.TEN));
        api.save(STORE,10L,PROFESSIONAL_PRICING,on);
        assertEquals(450, staff.pricesForService(10L,3L).get(7L).intValue());
        assertFalse(engine.store(11L).enabled(PROFESSIONAL_PRICING));
    }

    @Test void targetStoreAndAggregateNavigation() {
        api.save(STORE,10L,POS,off);
        assertThrows(AccessDeniedException.class, () -> engine.require(10L,POS));
        engine.require(11L,POS);
        assertTrue(engine.disabledPaths(owner).contains("/pos"));
        var all = UserScopeContext.builder().activeBusinessId(1L).workspaceStoreIds(List.of(10L,11L)).build();
        assertFalse(engine.disabledPaths(all).contains("/pos"));
        api.save(BUSINESS,1L,MAX_BOOKING_MINUTES,new CapabilityController.Change("SET",60));
        engine.checkBooking(11L,"STORE",60);
        assertThrows(IllegalArgumentException.class, () -> engine.checkBooking(10L,"STORE",61));
        engine.checkBooking(20L,"STORE",90);
        api.save(STORE,10L,HOME_VISITS,off);
        engine.checkBooking(10L,"ONLINE",30);
        assertThrows(AccessDeniedException.class, () -> engine.checkBooking(10L,"HOME",30));
    }
}
