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
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingCompletionInvoiceServiceTest {

    @Mock CustomerSubscriptionRepository subscriptionRepository;
    @Mock OrderService orderService;
    @Mock InvoiceDomainService invoiceDomainService;
    @Mock OrderItemRepository orderItemRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock BookingServiceRepository bookingServiceRepository;
    @InjectMocks BookingCompletionInvoiceService service;

    @Test
    void linksSubscriptionSaleInvoiceWithoutANewCharge() {
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setSubscriptionId(1L);
        CustomerSubscriptionEntity subscription = new CustomerSubscriptionEntity();
        subscription.setId(1L);
        subscription.setInvoiceId(22L);
        when(subscriptionRepository.findById(1L)).thenReturn(Optional.of(subscription));

        service.attach(booking);

        assertEquals(22L, booking.getInvoiceId());
        verify(orderService, never()).placeOrder(any());
        verify(invoiceDomainService, never()).generate(any(), any());
    }

    @Test
    void createsCashServiceInvoiceForWalkInBooking() {
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(6L);
        booking.setStoreId(1L);
        booking.setCustomerId(4L);
        booking.setServiceId(7L);
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(7L);
        offering.setStoreId(1L);
        offering.setAliasName("Saree Pico");
        when(bookingServiceRepository.findByBookingIdOrderById(6L)).thenReturn(List.of());
        when(servicesOfferedByStoreRepository.findById(7L)).thenReturn(Optional.of(offering));

        Order placed = new Order();
        placed.setId(9L);
        placed.setTotalAmount(80d);
        OrderItem savedItem = new OrderItem();
        savedItem.setId(15L);
        placed.setItems(List.of(savedItem));
        when(orderService.placeOrder(any())).thenReturn(placed);
        Invoice invoice = Invoice.builder().id(30L).build();
        when(invoiceDomainService.generate(9L, 1L)).thenReturn(invoice);

        service.attach(booking);

        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        verify(orderService).placeOrder(order.capture());
        assertEquals(3L, order.getValue().getItems().get(0).getItemType());
        assertEquals(7L, order.getValue().getItems().get(0).getItemIId());
        assertEquals("Saree Pico", order.getValue().getItems().get(0).getItemName());
        verify(orderService).recordCashReceipt(9L, 8000L);
        verify(orderService).completeOrder(9L);
        assertEquals(30L, booking.getInvoiceId());
        assertEquals(15L, booking.getOrderItemId());
    }

    @Test
    void invoicesEveryWalkInServiceOnTheBooking() {
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(8L);
        booking.setStoreId(1L);
        booking.setCustomerId(4L);
        booking.setServiceId(7L);
        BookingServiceEntity pico = new BookingServiceEntity();
        pico.setStoreServiceId(7L);
        BookingServiceEntity alterations = new BookingServiceEntity();
        alterations.setStoreServiceId(6L);
        when(bookingServiceRepository.findByBookingIdOrderById(8L)).thenReturn(List.of(pico, alterations));
        StoreOfferedServiceEntity picoOffering = new StoreOfferedServiceEntity();
        picoOffering.setId(7L);
        picoOffering.setStoreId(1L);
        picoOffering.setAliasName("Saree Pico");
        StoreOfferedServiceEntity alterationsOffering = new StoreOfferedServiceEntity();
        alterationsOffering.setId(6L);
        alterationsOffering.setStoreId(1L);
        alterationsOffering.setAliasName("Alterations");
        when(servicesOfferedByStoreRepository.findById(7L)).thenReturn(Optional.of(picoOffering));
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(alterationsOffering));
        Order placed = new Order();
        placed.setId(10L);
        placed.setTotalAmount(230d);
        OrderItem savedItem = new OrderItem();
        savedItem.setId(16L);
        placed.setItems(List.of(savedItem));
        when(orderService.placeOrder(any())).thenReturn(placed);
        when(invoiceDomainService.generate(10L, 1L)).thenReturn(Invoice.builder().id(31L).build());

        service.attach(booking);

        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        verify(orderService).placeOrder(order.capture());
        assertEquals(2, order.getValue().getItems().size());
        assertEquals(7L, order.getValue().getItems().get(0).getItemIId());
        assertEquals(6L, order.getValue().getItems().get(1).getItemIId());
        verify(orderService).recordCashReceipt(10L, 23000L);
        assertEquals(31L, booking.getInvoiceId());
    }
}
