package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.service.InvoiceDomainService;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.paymentmanagement.domain.model.PaymentInfo;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class BookingCompletionInvoiceService {
    private static final long ORDER_TYPE_SERVICE = 3L;

    private final CustomerSubscriptionRepository subscriptionRepository;
    private final OrderService orderService;
    private final InvoiceDomainService invoiceDomainService;
    private final OrderItemRepository orderItemRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final BookingServiceRepository bookingServiceRepository;

    public void attach(BookingDetailsEntity booking) {
        if (booking == null || booking.getInvoiceId() != null) {
            return;
        }
        if (booking.getSubscriptionId() != null) {
            booking.setInvoiceId(subscriptionInvoiceId(booking.getSubscriptionId()));
            return;
        }
        Invoice invoice = booking.getOrderItemId() == null
                ? createServiceInvoice(booking, true)
                : finishPrepaid(booking);
        booking.setInvoiceId(invoice.getId());
    }

    public void collectAtBooking(BookingDetailsEntity booking) {
        if (booking == null || booking.getSubscriptionId() != null) {
            throw new IllegalArgumentException("Only a walk-in booking can be paid when it is created");
        }
        if (booking.getOrderItemId() != null) {
            return;
        }
        createServiceInvoice(booking, false);
    }

    public void refundPrepaid(BookingDetailsEntity booking) {
        if (booking == null || booking.getOrderItemId() == null || booking.getInvoiceId() != null) {
            return;
        }
        OrderItemEntity item = orderItemRepository.findById(booking.getOrderItemId()).orElse(null);
        if (item == null || item.getOrder() == null || item.getOrder().getId() == null) {
            return;
        }
        orderService.refundBookingCash(item.getOrder().getId());
        booking.setOrderItemId(null);
    }

    private Long subscriptionInvoiceId(Long subscriptionId) {
        CustomerSubscriptionEntity subscription = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription not found"));
        if (subscription.getInvoiceId() == null) {
            throw new IllegalStateException("The subscription sale has no invoice");
        }
        return subscription.getInvoiceId();
    }

    private Invoice finishPrepaid(BookingDetailsEntity booking) {
        OrderItemEntity item = orderItemRepository.findById(booking.getOrderItemId())
                .orElseThrow(() -> new IllegalStateException("The paid booking order is missing"));
        if (item.getOrder() == null || item.getOrder().getId() == null) {
            throw new IllegalStateException("The paid booking order is missing");
        }
        Long orderId = item.getOrder().getId();
        orderService.completeBookingOrder(orderId);
        return invoiceDomainService.generateForBooking(orderId, booking.getStoreId());
    }

    private Invoice createServiceInvoice(BookingDetailsEntity booking, boolean finish) {
        List<Long> serviceIds = bookingServices(booking);
        if (booking.getStoreId() == null || booking.getCustomerId() == null || serviceIds.isEmpty()) {
            throw new IllegalArgumentException("A walk-in booking needs a store, customer and service before payment");
        }
        Order order = new Order();
        order.setStoreId(booking.getStoreId());
        order.setCustomerId(booking.getCustomerId());
        PaymentInfo payment = new PaymentInfo();
        payment.setPaymentMethod("CASH");
        order.setPaymentInfo(payment);
        List<OrderItem> items = new ArrayList<>();
        for (Long serviceId : serviceIds) {
            OrderItem item = new OrderItem();
            item.setItemType(ORDER_TYPE_SERVICE);
            item.setItemIId(serviceId);
            item.setQuantity(1);
            item.setItemName(serviceName(booking.getStoreId(), serviceId));
            items.add(item);
        }
        order.setItems(items);

        Map<Long, BigDecimal> staffPrices = staffPrices(booking);
        Order placed = staffPrices.isEmpty() ? orderService.placeOrder(order) : orderService.placeBookingOrder(order, staffPrices);
        double total = placed.getTotalAmount() == null ? 0d : placed.getTotalAmount();
        orderService.recordBookingCashReceipt(placed.getId(), Math.round(total * 100));
        booking.setOrderItemId(orderItemId(placed));
        if (!finish) {
            return null;
        }
        orderService.completeBookingOrder(placed.getId());
        return invoiceDomainService.generateForBooking(placed.getId(), booking.getStoreId());
    }

    private Long orderItemId(Order placed) {
        if (placed.getItems() != null) {
            for (OrderItem item : placed.getItems()) {
                if (item.getId() != null) {
                    return item.getId();
                }
            }
        }
        return orderItemRepository.findByOrder_Id(placed.getId()).stream()
                .map(OrderItemEntity::getId)
                .findFirst()
                .orElse(null);
    }

    private Map<Long, BigDecimal> staffPrices(BookingDetailsEntity booking) {
        Map<Long, BigDecimal> prices = new HashMap<>();
        if (booking.getId() == null) return prices;
        for (BookingServiceEntity row : bookingServiceRepository.findByBookingIdOrderById(booking.getId())) {
            if (row.getStaffPrice() != null) prices.put(row.getStoreServiceId(), row.getStaffPrice());
        }
        return prices;
    }

    private List<Long> bookingServices(BookingDetailsEntity booking) {
        List<Long> ids = booking.getId() == null ? List.of()
                : bookingServiceRepository.findByBookingIdOrderById(booking.getId()).stream()
                .map(BookingServiceEntity::getStoreServiceId)
                .toList();
        if (ids.isEmpty() && booking.getServiceId() != null) {
            return List.of(booking.getServiceId());
        }
        return ids;
    }

    private String serviceName(Long storeId, Long serviceId) {
        StoreOfferedServiceEntity offering = servicesOfferedByStoreRepository.findById(serviceId)
                .filter(service -> storeId.equals(service.getStoreId()))
                .orElseGet(() -> servicesOfferedByStoreRepository
                        .findByStoreIdAndBusinessServiceId(storeId, serviceId)
                        .orElse(null));
        if (offering != null && offering.getAliasName() != null && !offering.getAliasName().isBlank()) {
            return offering.getAliasName();
        }
        return "Service";
    }
}
