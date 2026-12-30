package biz.craftline.server.feature.ordermanagement.domain.service;

import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import java.util.List;

/**
 * Service interface for managing Order entities in the order management feature.
 */
public interface OrderService {
    boolean isStoreActive(Long storeId);
    List<Order> getAllOrders();
    List<Order> getOrdersByStoreId(Long storeId);
    List<Order> getOrdersByCustomerId(Long customerId);
    Order getOrder(Long id);
    Order placeOrder(Order order);

    /** Places a booking order using server-side professional prices keyed by store service. */
    Order placeBookingOrder(Order order, java.util.Map<Long, java.math.BigDecimal> servicePrices);
    Order recordCashReceipt(Long id, long amountReceivedMinor);
    Order recordBookingCashReceipt(Long id, long amountReceivedMinor);
    Order recordCreditReceipt(Long id);
    Order updateOrder(Long id, Order order);
    void deleteOrder(Long id);
    void cancelOrder(Long id);

    void refundPickup(Long id);
    void refundDelivery(Long id);
    void refundBookingCash(Long id);
    void completeOrder(Long id);
    void completeBookingOrder(Long id);
    Order updateOrderStatus(Long id, String status);
    Order saveDelivery(Long id, biz.craftline.server.feature.ordermanagement.domain.model.DeliveryInfo delivery);
    Order advanceDelivery(Long id, String status, String courier, String trackingNumber);
}
