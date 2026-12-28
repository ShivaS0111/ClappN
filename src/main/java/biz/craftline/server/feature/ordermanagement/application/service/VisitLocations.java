package biz.craftline.server.feature.ordermanagement.application.service;

public final class VisitLocations {
    private VisitLocations() {
    }

    public static String normalizeService(String value) {
        if (value == null || value.isBlank()) {
            return "STORE";
        }
        String normalized = value.trim().toUpperCase();
        if (!normalized.equals("STORE") && !normalized.equals("HOME") && !normalized.equals("BOTH")
                && !normalized.equals("ONLINE")) {
            throw new IllegalArgumentException("Visit location must be STORE, HOME, BOTH or ONLINE");
        }
        return normalized;
    }

    public static String normalizeBooking(String value) {
        if (value == null || value.isBlank()) {
            return "STORE";
        }
        String normalized = value.trim().toUpperCase();
        if (!normalized.equals("STORE") && !normalized.equals("HOME") && !normalized.equals("ONLINE")) {
            throw new IllegalArgumentException("Booking location must be STORE, HOME or ONLINE");
        }
        return normalized;
    }

    public static boolean supports(String serviceLocation, String bookingLocation) {
        String service = normalizeService(serviceLocation);
        String booking = normalizeBooking(bookingLocation);
        return "BOTH".equals(service) ? !"ONLINE".equals(booking) : service.equals(booking);
    }

    public static String normalizeMeetingLink(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 500) {
            throw new IllegalArgumentException("Meeting link is too long");
        }
        return trimmed;
    }

    public static boolean customerSeesMeetingLink(String status) {
        String value = biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.booking(status);
        return "BOOKING_CONFIRMED".equals(value) || "SESSION_INITIATED".equals(value)
                || "SESSION_IN_PROGRESS".equals(value) || "SESSION_COMPLETED".equals(value)
                || "BOOKING_CLOSED".equals(value);
    }
}
