package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.customermanagement.domain.model.Customer;
import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;
import biz.craftline.server.feature.ordermanagement.domain.model.DeliveryInfo;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeliveryWorkflowTest {
    private static final BillingCustomer CUSTOMER = BillingCustomer.capture(
            Customer.builder().id(9L).firstName("Mira").phone("12345").build());

    private static DeliveryInfo address(String value) {
        DeliveryInfo info = new DeliveryInfo();
        info.setAddress(value);
        return info;
    }

    private static OrderEntity order(long itemType) {
        OrderEntity order = new OrderEntity();
        order.setStatus("ORDER_ACCEPTED");
        order.setBillingCustomer(CUSTOMER);
        OrderItemEntity item = new OrderItemEntity();
        item.setItemType(itemType);
        order.setItems(List.of(item));
        return order;
    }

    @Test
    void requiresCustomerAddressAndPhysicalItem() {
        assertThrows(IllegalArgumentException.class,
                () -> DeliveryWorkflow.prepare(address("Lake Road"), BillingCustomer.legacy(null), List.of(1L)));
        assertThrows(IllegalArgumentException.class,
                () -> DeliveryWorkflow.prepare(address(" "), CUSTOMER, List.of(1L)));
        assertThrows(IllegalArgumentException.class, () -> DeliveryWorkflow.attach(order(3L), address("Lake Road")));
        OrderEntity pickup = order(1L);
        pickup.setCustomerPickup(true);
        assertThrows(IllegalStateException.class, () -> DeliveryWorkflow.attach(pickup, address("Lake Road")));
    }

    @Test
    void followsDeliverySteps() {
        OrderEntity order = order(1L);
        DeliveryWorkflow.attach(order, address("  Lake Road "));
        assertEquals("Lake Road", order.getDeliveryInfo().getAddress());
        assertThrows(IllegalStateException.class, () -> DeliveryWorkflow.advance(order, "OUT_FOR_DELIVERY", null, null));

        DeliveryWorkflow.advance(order, "ORDER_PACKED", null, null);
        DeliveryWorkflow.advance(order, "READY_FOR_DISPATCH", null, null);
        assertThrows(IllegalArgumentException.class, () -> DeliveryWorkflow.advance(order, "DELIVERY_ASSIGNED", "", null));
        DeliveryWorkflow.advance(order, "DELIVERY_ASSIGNED", "Ravi", "TRK1");
        assertEquals("Ravi", order.getDeliveryInfo().getCourierService());
        assertTrue(DeliveryWorkflow.cancellable(order));

        DeliveryWorkflow.advance(order, "OUT_FOR_DELIVERY", null, null);
        assertNotNull(order.getDeliveryInfo().getShippedDate());
        assertTrue(DeliveryWorkflow.acceptsCash(order));
        assertFalse(DeliveryWorkflow.cancellable(order));
        assertThrows(IllegalStateException.class, () -> DeliveryWorkflow.attach(order, address("Other")));

        DeliveryWorkflow.advance(order, "READY_FOR_DISPATCH", null, null);
        assertNull(order.getDeliveryInfo().getShippedDate());
        DeliveryWorkflow.delivered(order);
        assertNotNull(order.getDeliveryInfo().getDeliveryDate());
    }
}
