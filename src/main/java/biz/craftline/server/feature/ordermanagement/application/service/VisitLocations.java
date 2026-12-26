package biz.craftline.server.feature.ordermanagement.application.service;

public final class VisitLocations {
    private VisitLocations() {
    }

    public static String normalizeService(String value) {
        if (value == null || value.isBlank()) {
            return "STORE";
        }
        String normalized = value.trim().toUpperCase();
        if (!normalized.equals("STORE") && !normalized.equals("HOME") && !normalized.equals("BOTH")) {
            throw new IllegalArgumentException("Visit location must be STORE, HOME or BOTH");
        }
        return normalized;
    }

    public static String normalizeBooking(String value) {
        if (value == null || value.isBlank()) {
            return "STORE";
        }
        String normalized = value.trim().toUpperCase();
        if (!normalized.equals("STORE") && !normalized.equals("HOME")) {
            throw new IllegalArgumentException("Booking location must be STORE or HOME");
        }
        return normalized;
    }

    public static boolean supports(String serviceLocation, String bookingLocation) {
        String service = normalizeService(serviceLocation);
        String booking = normalizeBooking(bookingLocation);
        return "BOTH".equals(service) || service.equals(booking);
    }
}
