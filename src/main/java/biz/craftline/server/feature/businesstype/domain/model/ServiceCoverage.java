package biz.craftline.server.feature.businesstype.domain.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Where a service is offered to customers who are not yet linked to the store. */
public record ServiceCoverage(String mode, String city, List<String> areas, Double radiusKm,
                              Double latitude, Double longitude) {
    public static final String LINKED = "LINKED";
    public static final String INHERIT = "INHERIT";
    public static final String CITY = "CITY";
    public static final String AREA = "AREA";
    public static final String DISTANCE = "DISTANCE";
    private static final double MAX_RADIUS_KM = 500;

    /** The location a customer searches from. */
    public record Search(String city, String area, Double latitude, Double longitude, Double maxDistanceKm) {
        public boolean present() {
            return clean(city) != null || clean(area) != null || validPoint(latitude, longitude);
        }
    }

    public static ServiceCoverage normalize(ServiceCoverage input, boolean allowInherit) {
        if (input == null) return null;
        String mode = input.mode() == null ? LINKED : input.mode().strip().toUpperCase(Locale.ROOT);
        switch (mode) {
            case INHERIT -> {
                if (!allowInherit) throw new IllegalArgumentException("Choose a service coverage");
                return new ServiceCoverage(INHERIT, null, List.of(), null, null, null);
            }
            case LINKED -> {
                return new ServiceCoverage(LINKED, null, List.of(), null, null, null);
            }
            case CITY -> {
                String city = place(input.city());
                if (city == null) throw new IllegalArgumentException("Enter the city where this service operates");
                return new ServiceCoverage(CITY, city, List.of(), null, null, null);
            }
            case AREA -> {
                Map<String, String> areas = new LinkedHashMap<>();
                if (input.areas() != null) for (String value : input.areas()) {
                    String area = place(value);
                    if (area != null) areas.putIfAbsent(key(area), area);
                }
                if (areas.isEmpty()) throw new IllegalArgumentException("Enter at least one operating area or pincode");
                if (areas.size() > 100) throw new IllegalArgumentException("Enter up to 100 operating areas");
                return new ServiceCoverage(AREA, place(input.city()), List.copyOf(areas.values()), null, null, null);
            }
            case DISTANCE -> {
                Double radius = input.radiusKm();
                if (radius == null || !Double.isFinite(radius) || radius <= 0 || radius > MAX_RADIUS_KM)
                    throw new IllegalArgumentException("Enter an operating distance up to 500 km");
                if (!validPoint(input.latitude(), input.longitude()))
                    throw new IllegalArgumentException("Set the location this service operates from");
                return new ServiceCoverage(DISTANCE, place(input.city()), List.of(), radius, input.latitude(), input.longitude());
            }
            default -> throw new IllegalArgumentException("Choose a service coverage");
        }
    }

    public static ServiceCoverage effective(ServiceCoverage store, ServiceCoverage catalog) {
        return store != null && !INHERIT.equals(store.mode()) ? store : catalog;
    }

    public boolean discoverable() {
        return CITY.equals(mode) || AREA.equals(mode) || DISTANCE.equals(mode);
    }

    public boolean covers(Search search) {
        if (search == null || !discoverable()) return false;
        return switch (mode) {
            case CITY -> same(city, search.city());
            case AREA -> (city == null || same(city, search.city()))
                    && areas != null && areas.stream().anyMatch(area -> same(area, search.area()));
            case DISTANCE -> {
                Double distance = distanceKm(search);
                if (distance == null || radiusKm == null || distance > radiusKm) yield false;
                Double limit = search.maxDistanceKm();
                yield limit == null || limit <= 0 || distance <= limit;
            }
            default -> false;
        };
    }

    public Double distanceKm(Search search) {
        if (search == null || !validPoint(latitude, longitude) || !validPoint(search.latitude(), search.longitude()))
            return null;
        double dLat = Math.toRadians(search.latitude() - latitude);
        double dLon = Math.toRadians(search.longitude() - longitude);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(search.latitude())) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static boolean validPoint(Double lat, Double lon) {
        return lat != null && lon != null && Double.isFinite(lat) && Double.isFinite(lon)
                && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }

    private static boolean same(String left, String right) {
        String a = clean(left);
        String b = clean(right);
        return a != null && b != null && key(a).equals(key(b));
    }

    private static String key(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private static String place(String value) {
        String text = clean(value);
        if (text != null && text.length() > 100) throw new IllegalArgumentException("Place names must be 100 characters or fewer");
        return text;
    }

    private static String clean(String value) {
        if (value == null || value.isBlank()) return null;
        return value.strip().replaceAll("\\s+", " ");
    }
}
