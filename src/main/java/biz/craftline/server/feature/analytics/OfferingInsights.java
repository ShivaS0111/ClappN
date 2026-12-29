package biz.craftline.server.feature.analytics;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Catalog attributes and activity for the products or services offered by stores. */
public record OfferingInsights(String from, String to, String today, boolean sales, boolean bookings,
                               List<Catalog> catalog, List<Activity> activity, List<Event> todayOrders,
                               List<Event> todayBookings) {
    public record Ref(long id, String name) {}

    /** Attributes of the business catalog item an offering points to. */
    public record Catalog(long id, String name, List<Ref> categories, List<Ref> brands, List<Ref> businessTypes,
                          Long duration, List<String> searchNames) {}

    public record Activity(long offeringId, long orders, long quantity, Map<String, BigDecimal> revenue,
                           long bookings, long completedBookings, long upcomingBookings, Double rating, long ratings) {}

    public record Event(long id, long offeringId) {}
}
