package biz.craftline.server.feature.ordermanagement.application.enums;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class LifecycleStatuses {
    private static final Map<String, String> ORDER_ALIASES = Map.ofEntries(
            Map.entry("CREATED", "ORDER_PLACED"),
            Map.entry("CONFIRMED", "ORDER_ACCEPTED"),
            Map.entry("PACKED", "ORDER_PACKED"),
            Map.entry("SHIPPED", "ORDER_DISPATCHED"),
            Map.entry("PARTIALLY_SHIPPED", "PARTIALLY_COMPLETED"),
            Map.entry("NO_SHOW", "CUSTOMER_NO_SHOW")
    );
    private static final Map<String, String> BOOKING_ALIASES = Map.of(
            "PENDING", "BOOKING_PLACED",
            "CONFIRMED", "BOOKING_CONFIRMED",
            "IN_PROGRESS", "SERVICE_INITIATED",
            "COMPLETED", "SERVICE_COMPLETED",
            "NO_SHOW", "CUSTOMER_NO_SHOW"
    );
    private static final Set<String> OPEN_ORDERS = Set.of(
            "ORDER_PLACED", "ORDER_ACCEPTED", "ORDER_INITIATED", "ORDER_PACKED",
            "READY_FOR_PICKUP", "PICKUP_INITIATED", "READY_FOR_DISPATCH", "DELIVERY_ASSIGNED",
            "ORDER_DISPATCHED", "OUT_FOR_DELIVERY", "ON_HOLD", "RESCHEDULE_REQUESTED", "RESCHEDULED");
    private static final Set<String> CASH_RECEIPT_ORDERS = Set.of(
            "ORDER_PLACED", "ORDER_ACCEPTED", "ORDER_INITIATED", "ORDER_PACKED",
            "READY_FOR_PICKUP", "PICKUP_INITIATED", "READY_FOR_DISPATCH");
    private static final Set<String> CANCELLABLE_ORDERS = Set.of(
            "ORDER_PLACED", "ORDER_ACCEPTED", "ORDER_INITIATED", "READY_FOR_PICKUP", "ON_HOLD");
    private static final Set<String> COMPLETABLE_ORDERS = Set.of(
            "ORDER_PLACED", "ORDER_ACCEPTED", "ORDER_INITIATED", "ORDER_PACKED",
            "READY_FOR_PICKUP", "PICKUP_INITIATED", "READY_FOR_DISPATCH", "DELIVERY_ASSIGNED",
            "ORDER_DISPATCHED", "OUT_FOR_DELIVERY");
    private static final Set<String> SETTLED_ORDERS = Set.of(
            "COMPLETED", "PICKUP_COMPLETED", "DELIVERED", "SERVICE_COMPLETED", "BOOKING_CLOSED");
    private static final Set<String> OPEN_BOOKINGS = Set.of(
            "BOOKING_PLACED", "BOOKING_ACCEPTED", "BOOKING_CONFIRMED", "CUSTOMER_ARRIVED",
            "STAFF_ASSIGNED", "STAFF_DISPATCHED", "STAFF_ARRIVED", "SERVICE_INITIATED",
            "SESSION_INITIATED", "SESSION_IN_PROGRESS", "RESCHEDULE_REQUESTED", "RESCHEDULED", "ON_HOLD");
    private static final Set<String> CUSTOMER_CHANGEABLE = Set.of(
            "BOOKING_PLACED", "BOOKING_ACCEPTED", "BOOKING_CONFIRMED", "RESCHEDULED");
    private static final Set<String> SLOT_BLOCKING = Set.of(
            "BOOKING_PLACED", "BOOKING_ACCEPTED", "BOOKING_CONFIRMED", "CUSTOMER_ARRIVED",
            "STAFF_ASSIGNED", "STAFF_DISPATCHED", "STAFF_ARRIVED", "SERVICE_INITIATED",
            "SESSION_INITIATED", "SESSION_IN_PROGRESS", "RESCHEDULE_REQUESTED", "RESCHEDULED", "ON_HOLD");
    private static final Set<String> VISIT_CONSUMING = Set.of(
            "SERVICE_COMPLETED", "SESSION_COMPLETED", "BOOKING_CLOSED", "CUSTOMER_NO_SHOW");

    private LifecycleStatuses() {}

    public static String order(String status, boolean pickup) {
        String value = upper(status);
        if (value.isEmpty()) return value;
        if ("BLOCKED".equals(value)) return pickup ? "READY_FOR_PICKUP" : "ORDER_ACCEPTED";
        if ("COMPLETED".equals(value) && pickup) return "PICKUP_COMPLETED";
        return ORDER_ALIASES.getOrDefault(value, value);
    }

    public static String booking(String status) {
        String value = upper(status);
        return BOOKING_ALIASES.getOrDefault(value, value);
    }

    public static OrderStatus parseOrder(String status, boolean pickup) {
        String canonical = order(status, pickup);
        try {
            return OrderStatus.valueOf(canonical);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid order status: " + status + ". Allowed: " + java.util.Arrays.toString(OrderStatus.values()));
        }
    }

    public static String placedReserved(boolean pickup) {
        return placedReserved(pickup, false);
    }

    public static String placedReserved(boolean pickup, boolean delivery) {
        if (pickup) return OrderStatus.READY_FOR_PICKUP.name();
        return OrderStatus.ORDER_ACCEPTED.name();
    }

    public static String completedSale(boolean pickup, boolean delivery) {
        if (pickup) return OrderStatus.PICKUP_COMPLETED.name();
        if (delivery) return OrderStatus.DELIVERED.name();
        return OrderStatus.COMPLETED.name();
    }

    public static boolean sameOrder(String left, String right, boolean pickup) {
        return order(left, pickup).equals(order(right, pickup));
    }

    public static boolean isOpenOrder(String status, boolean pickup) {
        return OPEN_ORDERS.contains(order(status, pickup));
    }

    public static boolean acceptsCash(String status, boolean pickup) {
        return CASH_RECEIPT_ORDERS.contains(order(status, pickup));
    }

    public static boolean isCancellableOrder(String status, boolean pickup) {
        return CANCELLABLE_ORDERS.contains(order(status, pickup));
    }

    public static boolean isCompletableOrder(String status, boolean pickup) {
        return COMPLETABLE_ORDERS.contains(order(status, pickup));
    }

    public static boolean isSettledSale(String status, boolean pickup) {
        return SETTLED_ORDERS.contains(order(status, pickup));
    }

    public static boolean isTerminalOrder(String status, boolean pickup) {
        String value = order(status, pickup);
        return "CANCELLED".equals(value) || "REJECTED".equals(value) || "EXPIRED".equals(value)
                || "FAILED".equals(value) || isSettledSale(status, pickup)
                || "RETURNED".equals(value) || "EXCHANGED".equals(value);
    }

    public static boolean isOpenBooking(String status) {
        return OPEN_BOOKINGS.contains(booking(status));
    }

    public static boolean customerCanChange(String status) {
        return CUSTOMER_CHANGEABLE.contains(booking(status));
    }

    public static boolean blocksSlot(String status) {
        return SLOT_BLOCKING.contains(booking(status));
    }

    public static boolean consumesVisit(String status) {
        return VISIT_CONSUMING.contains(booking(status));
    }

    public static boolean closesBookingWork(String status) {
        String value = booking(status);
        return "SERVICE_COMPLETED".equals(value) || "SESSION_COMPLETED".equals(value) || "BOOKING_CLOSED".equals(value);
    }

    private static String upper(String status) {
        return status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
    }
}
