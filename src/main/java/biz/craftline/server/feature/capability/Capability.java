package biz.craftline.server.feature.capability;

import java.util.List;

public enum Capability {
    POS("Point of sale", "/pos"),
    SERVICE_ADD_ONS("Service add-ons"),
    ADD_ON_EXTENDS_DURATION("Add-on appointment duration", 0, 1),
    PROFESSIONAL_PRICING("Professional-specific service pricing"),
    BOOKINGS("Bookings", "/bookings"),
    HOME_VISITS("Home visits", "/home-visits"),
    LOT_MANAGEMENT("Lot management", "/manage-lots"),
    PACKAGES("Package sales and management", "/packages"),
    PICKUP("Customer pickup orders"),
    DELIVERY("Customer home delivery"),
    SUBSCRIPTIONS("Subscription sales and management", "/subscriptions"),
    MAX_BOOKING_MINUTES("Maximum booking duration in minutes", 0, 1440),
    PRESCRIPTION_UPLOAD("Prescription upload", 0, 1),
    CREDIT("Customer credit");

    public final String label;
    public final int platformDefault;
    public final int maximum;
    public final List<String> paths;

    Capability(String label, String... paths) {
        this(label, 1, 1, paths);
    }

    Capability(String label, int platformDefault, int maximum, String... paths) {
        this.label = label;
        this.platformDefault = platformDefault;
        this.maximum = maximum;
        this.paths = List.of(paths);
    }
}
