package biz.craftline.server.feature.paymentmanagement.application;

import java.util.Locale;
import java.util.Map;

public final class PaymentStatuses {
    public static final String PENDING = "PAYMENT_PENDING";
    public static final String INITIATED = "PAYMENT_INITIATED";
    public static final String PARTIALLY_PAID = "PAYMENT_PARTIALLY_PAID";
    public static final String COMPLETED = "PAYMENT_COMPLETED";
    public static final String FAILED = "PAYMENT_FAILED";
    public static final String REFUND_INITIATED = "PAYMENT_REFUND_INITIATED";
    public static final String PARTIALLY_REFUNDED = "PAYMENT_PARTIALLY_REFUNDED";
    public static final String REFUNDED = "PAYMENT_REFUNDED";

    private static final Map<String, String> ALIASES = Map.of(
            "PENDING", PENDING,
            "PAID", COMPLETED,
            "SUCCESS", COMPLETED,
            "FAILED", FAILED,
            "REFUNDED", REFUNDED,
            "PARTIALLY_REFUNDED", PARTIALLY_REFUNDED
    );

    private PaymentStatuses() {}

    public static String canonical(String status) {
        if (status == null || status.isBlank()) return "";
        String value = status.trim().toUpperCase(Locale.ROOT);
        if (value.startsWith("PAYMENT_")) return value;
        return ALIASES.getOrDefault(value, value);
    }

    public static boolean isPending(String status) {
        String value = canonical(status);
        return value.isEmpty() || PENDING.equals(value) || INITIATED.equals(value);
    }

    public static boolean isCompleted(String status) {
        return COMPLETED.equals(canonical(status));
    }

    public static boolean isRefunded(String status) {
        String value = canonical(status);
        return REFUNDED.equals(value) || PARTIALLY_REFUNDED.equals(value) || REFUND_INITIATED.equals(value);
    }

    public static boolean isFailed(String status) {
        return FAILED.equals(canonical(status));
    }
}
