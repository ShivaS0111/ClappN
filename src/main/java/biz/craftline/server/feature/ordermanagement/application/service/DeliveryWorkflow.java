package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;
import biz.craftline.server.feature.ordermanagement.domain.model.DeliveryInfo;
import biz.craftline.server.feature.ordermanagement.infra.entity.DeliveryInfoEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Staff home delivery steps for an order that carries delivery details. */
public final class DeliveryWorkflow {
    private static final Map<String, String> NEXT = Map.of(
            "ORDER_PLACED", "ORDER_PACKED",
            "ORDER_ACCEPTED", "ORDER_PACKED",
            "ORDER_INITIATED", "ORDER_PACKED",
            "ORDER_PACKED", "READY_FOR_DISPATCH",
            "READY_FOR_DISPATCH", "DELIVERY_ASSIGNED",
            "DELIVERY_ASSIGNED", "OUT_FOR_DELIVERY",
            "ORDER_DISPATCHED", "OUT_FOR_DELIVERY");
    private static final Set<String> BEFORE_DISPATCH = Set.of(
            "ORDER_PLACED", "ORDER_ACCEPTED", "ORDER_INITIATED", "ORDER_PACKED",
            "READY_FOR_DISPATCH", "DELIVERY_ASSIGNED");

    private DeliveryWorkflow() {}

    public static boolean isDelivery(OrderEntity order) {
        return !order.isCustomerPickup() && order.getDeliveryInfo() != null;
    }

    public static boolean acceptsCash(OrderEntity order) {
        return isDelivery(order) && LifecycleStatuses.isCompletableOrder(order.getStatus(), false);
    }

    public static boolean cancellable(OrderEntity order) {
        return isDelivery(order) && BEFORE_DISPATCH.contains(LifecycleStatuses.order(order.getStatus(), false));
    }

    public static DeliveryInfo prepare(DeliveryInfo input, BillingCustomer customer, Collection<Long> itemTypes) {
        if (customer == null || Boolean.TRUE.equals(customer.getGuest()) || blank(customer.getPhone())) {
            throw new IllegalArgumentException("Home delivery needs a customer with a phone number");
        }
        if (itemTypes.stream().noneMatch(type -> type != null && (type == 1L || type == 4L))) {
            throw new IllegalArgumentException("Home delivery needs at least one product or package");
        }
        DeliveryInfo delivery = new DeliveryInfo();
        delivery.setAddress(required(input.getAddress(), "Enter a delivery address"));
        return delivery;
    }

    public static void attach(OrderEntity order, DeliveryInfo input) {
        if (order.isCustomerPickup()) throw new IllegalStateException("Pickup orders cannot be delivered");
        String status = LifecycleStatuses.order(order.getStatus(), false);
        if (!BEFORE_DISPATCH.contains(status)) {
            throw new IllegalStateException("Delivery details cannot change in status: " + status);
        }
        var types = order.getItems() == null ? java.util.List.<Long>of()
                : order.getItems().stream().map(item -> item.getItemType()).toList();
        DeliveryInfo prepared = prepare(input, order.getBillingCustomer(), types);
        if (order.getDeliveryInfo() == null) order.setDeliveryInfo(new DeliveryInfoEntity());
        order.getDeliveryInfo().setAddress(prepared.getAddress());
    }

    public static void advance(OrderEntity order, String target, String courier, String trackingNumber) {
        if (!isDelivery(order)) throw new IllegalStateException("This order is not a home delivery");
        String current = LifecycleStatuses.order(order.getStatus(), false);
        String next = LifecycleStatuses.order(target, false);
        DeliveryInfoEntity delivery = order.getDeliveryInfo();
        boolean returning = "OUT_FOR_DELIVERY".equals(current) && "READY_FOR_DISPATCH".equals(next);
        if (!returning && !next.equals(NEXT.get(current))) {
            throw new IllegalStateException("Cannot move delivery from " + current + " to " + next);
        }
        if ("DELIVERY_ASSIGNED".equals(next)) {
            delivery.setCourierService(required(courier, "Enter who will deliver this order"));
            delivery.setTrackingNumber(optional(trackingNumber));
        } else if ("OUT_FOR_DELIVERY".equals(next)) {
            delivery.setShippedDate(LocalDateTime.now());
        } else if (returning) {
            delivery.setShippedDate(null);
        }
        order.setStatus(next);
    }

    public static void delivered(OrderEntity order) {
        if (isDelivery(order)) order.getDeliveryInfo().setDeliveryDate(LocalDateTime.now());
    }

    private static String required(String value, String message) {
        String text = optional(value);
        if (text == null) throw new IllegalArgumentException(message);
        return text;
    }

    private static String optional(String value) {
        if (blank(value)) return null;
        String text = value.strip();
        if (text.length() > 255) throw new IllegalArgumentException("Delivery details must be 255 characters or fewer");
        return text;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
