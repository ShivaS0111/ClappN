package biz.craftline.server.feature.businessstore.domain.model;

import biz.craftline.server.feature.capability.Capability;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StoreSetupTest {
    @Test
    void createRequiresLocationAndAnOffering() {
        Store missing = complete().address(" ").build();
        assertEquals("Store location is required",
                assertThrows(IllegalArgumentException.class, () -> StoreSetup.requireCreate(missing)).getMessage());

        Store noCountry = complete().countryCode(null).build();
        assertEquals("Country is required",
                assertThrows(IllegalArgumentException.class, () -> StoreSetup.requireCreate(noCountry)).getMessage());

        Store noOffer = complete().offerProducts(false).offerServices(false).offerPackages(false).build();
        assertEquals("Choose products, services, or packages",
                assertThrows(IllegalArgumentException.class, () -> StoreSetup.requireCreate(noOffer)).getMessage());
    }

    @Test
    void coordinatesAreOptionalButMustBeAPair() {
        StoreSetup.requireCreate(complete().build());
        Store half = complete().latitude(17.3).build();
        assertThrows(IllegalArgumentException.class, () -> StoreSetup.requireCreate(half));
        StoreSetup.requireCreate(complete().latitude(17.3).longitude(78.4).build());
    }

    @Test
    void productStoreRequiresPosAndLeavesOptionalChoicesUnset() {
        Store store = complete().capabilities(Map.of("PICKUP", 1)).build();
        var plan = StoreSetup.plan(store);
        assertEquals(1, plan.get(Capability.POS));
        assertEquals(1, plan.get(Capability.PICKUP));
        assertFalse(plan.containsKey(Capability.DELIVERY));
        assertFalse(plan.containsKey(Capability.PRESCRIPTION_UPLOAD));
        assertEquals(0, plan.get(Capability.BOOKINGS));
        assertEquals(0, plan.get(Capability.PACKAGES));
    }

    @Test
    void serviceStoreRequiresBookingsAndCanLeaveHomeVisitsForLater() {
        Store store = complete().offerProducts(false).offerServices(true).build();
        var plan = StoreSetup.plan(store);
        assertEquals(1, plan.get(Capability.BOOKINGS));
        assertFalse(plan.containsKey(Capability.HOME_VISITS));
        assertEquals(0, plan.get(Capability.POS));
        assertEquals(0, plan.get(Capability.PACKAGES));
    }

    @Test
    void requiredCapabilityCannotBeTurnedOffAtCreate() {
        Store store = complete().capabilities(Map.of("POS", 0)).build();
        assertThrows(IllegalArgumentException.class, () -> StoreSetup.plan(store));
    }

    private static Store.StoreBuilder complete() {
        return Store.builder()
                .address("12 Lake Road")
                .area("Karmanghat")
                .city("Hyderabad")
                .state("Telangana")
                .countryCode("IN")
                .offerProducts(true)
                .offerServices(false)
                .offerPackages(false);
    }
}
