package biz.craftline.server.feature.businessstore.domain.model;

import biz.craftline.server.feature.capability.Capability;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static biz.craftline.server.feature.capability.Capability.*;

/**
 * Create-time store location, offerings and the capability choices that follow from them.
 * Optional capability values may be left unset so the store can configure them later.
 */
public final class StoreSetup {
    private StoreSetup() {}

    public static final List<Capability> PRODUCT_CAPABILITIES = List.of(POS, PICKUP, DELIVERY, LOT_MANAGEMENT, PRESCRIPTION_UPLOAD);
    public static final List<Capability> SERVICE_CAPABILITIES = List.of(
            BOOKINGS, HOME_VISITS, SERVICE_ADD_ONS, ADD_ON_EXTENDS_DURATION,
            PROFESSIONAL_PRICING, SUBSCRIPTIONS, MAX_BOOKING_MINUTES);
    public static final List<Capability> PACKAGE_CAPABILITIES = List.of(PACKAGES);

    public static void requireCreate(Store store) {
        requireLocation(store);
        requireOfferings(store);
        plan(store);
    }

    public static void requireLocation(Store store) {
        requireText(store.getAddress(), "Store location is required");
        requireText(store.getArea(), "Area is required");
        requireText(store.getCity(), "City is required");
        requireText(store.getState(), "State is required");
        if (blank(store.getCountryCode())) throw new IllegalArgumentException("Country is required");
        StoreCurrency.code(store.getCountryCode());
        requireCoordinates(store.getLatitude(), store.getLongitude());
    }

    public static void requireOfferings(Store store) {
        if (!Boolean.TRUE.equals(store.getOfferProducts())
                && !Boolean.TRUE.equals(store.getOfferServices())
                && !Boolean.TRUE.equals(store.getOfferPackages())) {
            throw new IllegalArgumentException("Choose products, services, or packages");
        }
    }

    public static boolean offeringsProvided(Store store) {
        return store.getOfferProducts() != null || store.getOfferServices() != null || store.getOfferPackages() != null;
    }

    public static boolean locationProvided(Store store) {
        return !blank(store.getAddress()) || !blank(store.getArea()) || !blank(store.getCity())
                || !blank(store.getState()) || !blank(store.getCountryCode())
                || store.getLatitude() != null || store.getLongitude() != null;
    }

    /**
     * Values to write for this store. A null value means inherit, so an optional choice can be configured later.
     * Capabilities for an offering the store does not sell are turned off.
     */
    public static Map<Capability, Integer> plan(Store store) {
        Map<Capability, Integer> requested = parse(store.getCapabilities());
        Map<Capability, Integer> planned = new EnumMap<>(Capability.class);
        boolean products = Boolean.TRUE.equals(store.getOfferProducts());
        boolean services = Boolean.TRUE.equals(store.getOfferServices());
        boolean packages = Boolean.TRUE.equals(store.getOfferPackages());

        if (products) {
            planned.put(POS, requiredOn(requested, POS, "Point of sale is required when the store offers products"));
            optional(planned, requested, PICKUP, DELIVERY, LOT_MANAGEMENT, PRESCRIPTION_UPLOAD);
        } else {
            off(planned, PRODUCT_CAPABILITIES);
        }

        if (services) {
            planned.put(BOOKINGS, requiredOn(requested, BOOKINGS, "Bookings are required when the store offers services"));
            optional(planned, requested, HOME_VISITS, SERVICE_ADD_ONS, ADD_ON_EXTENDS_DURATION,
                    PROFESSIONAL_PRICING, SUBSCRIPTIONS, MAX_BOOKING_MINUTES);
            if (Integer.valueOf(1).equals(planned.get(HOME_VISITS)) && !Integer.valueOf(1).equals(planned.get(BOOKINGS))) {
                throw new IllegalArgumentException("Home visits require bookings");
            }
        } else {
            off(planned, SERVICE_CAPABILITIES);
        }

        if (packages) {
            planned.put(PACKAGES, requiredOn(requested, PACKAGES, "Packages are required when the store offers packages"));
        } else {
            planned.put(PACKAGES, 0);
        }
        return planned;
    }

    private static Map<Capability, Integer> parse(Map<String, Integer> raw) {
        Map<Capability, Integer> requested = new EnumMap<>(Capability.class);
        if (raw == null) return requested;
        for (Map.Entry<String, Integer> entry : raw.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) continue;
            Capability key;
            try {
                key = Capability.valueOf(entry.getKey());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unknown store capability");
            }
            Integer value = entry.getValue();
            if (value != null && (value < 0 || value > key.maximum)) {
                throw new IllegalArgumentException(key.label + " value is out of range");
            }
            requested.put(key, value);
        }
        return requested;
    }

    private static int requiredOn(Map<Capability, Integer> requested, Capability key, String message) {
        Integer value = requested.get(key);
        if (value != null && value != 1) throw new IllegalArgumentException(message);
        return 1;
    }

    private static void optional(Map<Capability, Integer> planned, Map<Capability, Integer> requested, Capability... keys) {
        for (Capability key : keys) {
            if (requested.containsKey(key)) planned.put(key, requested.get(key));
        }
    }

    private static void off(Map<Capability, Integer> planned, List<Capability> keys) {
        for (Capability key : keys) planned.put(key, 0);
    }

    private static void requireCoordinates(Double latitude, Double longitude) {
        if (latitude == null && longitude == null) return;
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("Enter both latitude and longitude, or leave both blank");
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Latitude or longitude is out of range");
        }
    }

    private static void requireText(String value, String message) {
        if (blank(value)) throw new IllegalArgumentException(message);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public static List<Capability> related(Store store) {
        List<Capability> keys = new ArrayList<>();
        if (Boolean.TRUE.equals(store.getOfferProducts())) keys.addAll(PRODUCT_CAPABILITIES);
        if (Boolean.TRUE.equals(store.getOfferServices())) keys.addAll(SERVICE_CAPABILITIES);
        if (Boolean.TRUE.equals(store.getOfferPackages())) keys.addAll(PACKAGE_CAPABILITIES);
        return keys;
    }
}
