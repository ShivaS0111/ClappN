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

import java.util.ArrayList;
import java.util.List;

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
        Invoice invoice = createServiceInvoice(booking);
        booking.setInvoiceId(invoice.getId());
    }

    private Long subscriptionInvoiceId(Long subscriptionId) {
        CustomerSubscriptionEntity subscription = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription not found"));
        if (subscription.getInvoiceId() == null) {
            throw new IllegalStateException("The subscription sale has no invoice");
        }
        return subscription.getInvoiceId();
    }

    private Invoice createServiceInvoice(BookingDetailsEntity booking) {
        List<Long> serviceIds = bookingServices(booking);
        if (booking.getStoreId() == null || booking.getCustomerId() == null || serviceIds.isEmpty()) {
            throw new IllegalArgumentException("A completed booking needs a store, customer and service before invoicing");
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

        Order placed = orderService.placeOrder(order);
        double total = placed.getTotalAmount() == null ? 0d : placed.getTotalAmount();
        orderService.recordCashReceipt(placed.getId(), Math.round(total * 100));
        orderService.completeOrder(placed.getId());
        Invoice invoice = invoiceDomainService.generate(placed.getId(), booking.getStoreId());
        booking.setOrderItemId(orderItemId(placed));
        return invoice;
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
