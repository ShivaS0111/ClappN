package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceRepository;
import biz.craftline.server.feature.ordermanagement.application.service.BookingDetailsNameEnricher;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import biz.craftline.server.feature.paymentmanagement.infra.repository.PaymentTransactionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.*;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RelationshipActivityTest {
    private final BookingServiceRepository bookingServices = mock(BookingServiceRepository.class);
    private final BookingDetailsNameEnricher names = mock(BookingDetailsNameEnricher.class);
    private final CustomerSubscriptionRepository subscriptions = mock(CustomerSubscriptionRepository.class);
    private final CustomerSubscriptionSeatRepository seats = mock(CustomerSubscriptionSeatRepository.class);
    private final CustomerSubscriptionEntitlementRepository entitlements = mock(CustomerSubscriptionEntitlementRepository.class);
    private final CustomerSubscriptionVisitRepository visits = mock(CustomerSubscriptionVisitRepository.class);
    private final StoreSubscriptionPackageRepository packages = mock(StoreSubscriptionPackageRepository.class);
    private final ServicesOfferedByStoreRepository services = mock(ServicesOfferedByStoreRepository.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final RelationshipActivity activity = new RelationshipActivity(bookingServices, names, subscriptions, seats,
            entitlements, visits, packages, services, mock(CustomerRepository.class), invoices,
            mock(PaymentTransactionRepository.class));

    @Test
    void bookingsCarryServiceNamesAndLinkedOrders() {
        var booking = new BookingDetailsEntity();
        booking.setId(5L);
        booking.setStoreId(1L);
        booking.setOrderItemId(9L);
        booking.setBookingStatus("BOOKING_PLACED");
        booking.setAppointmentDate(java.sql.Date.valueOf("2026-12-28"));
        var service = new BookingServiceEntity();
        service.setStoreServiceId(3L);
        when(bookingServices.findByBookingIdOrderById(5L)).thenReturn(List.of(service));
        when(names.enrichAll(any())).thenAnswer(call -> {
            List<biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO> rows = call.getArgument(0);
            assertEquals(List.of(3L), rows.get(0).getServiceIds());
            rows.get(0).setServiceName("Haircut");
            return rows;
        });
        var item = new OrderItemEntity();
        item.setId(9L);
        var order = order();
        order.setItems(List.of(item));

        var row = activity.bookings(List.of(booking), List.of(order)).get(0);
        assertEquals("Haircut", row.service());
        assertEquals("2026-12-28", row.date());
        assertEquals(4L, row.orderId());
    }

    @Test
    void subscriptionsStayInAllowedStoresAndCountReservedVisits() {
        var sold = subscription(1L, 1L);
        var other = subscription(2L, 2L);
        when(subscriptions.findByBuyerCustomerId(100L)).thenReturn(List.of(sold, other));
        var seat = new CustomerSubscriptionSeatEntity();
        seat.setSubscription(sold);
        seat.setCustomerId(100L);
        when(seats.findByCustomerId(100L)).thenReturn(List.of(seat));
        when(seats.findBySubscription_IdOrderBySeatNumberAsc(1L)).thenReturn(List.of(seat));
        var entitlement = new CustomerSubscriptionEntitlementEntity();
        entitlement.setStoreServiceId(3L);
        entitlement.setVisitQuota(5);
        entitlement.setRemainingVisits(3);
        when(entitlements.findBySubscription_Id(1L)).thenReturn(List.of(entitlement));
        when(visits.findBySubscriptionIdAndStoreServiceIdAndStatus(1L, 3L, "RESERVED"))
                .thenReturn(List.of(new CustomerSubscriptionVisitEntity()));
        var offering = new StoreOfferedServiceEntity();
        offering.setAliasName("Haircut");
        when(services.findById(3L)).thenReturn(Optional.of(offering));

        var rows = activity.subscriptions(Map.of(100L, Set.of(1L)), null);
        assertEquals(1, rows.size());
        assertEquals("EXPIRED", rows.get(0).status());
        assertTrue(rows.get(0).buyer());
        assertEquals(2, rows.get(0).visits().get(0).remaining());
    }

    @Test
    void paymentsIncludeCashAndTheActiveInvoice() {
        var order = order();
        var info = new PaymentInfoEntity();
        info.setPaymentMethod("CASH");
        info.setAmount(100.0);
        info.setCashReceivedMinor(15000L);
        order.setPaymentInfo(info);
        var voided = new InvoiceEntity();
        voided.setId(8L);
        voided.setOrderId(4L);
        voided.setStatus(InvoiceStatus.VOID);
        var paid = new InvoiceEntity();
        paid.setId(7L);
        paid.setOrderId(4L);
        paid.setStatus(InvoiceStatus.PAID);
        when(invoices.findByOrderIdInOrderByIdDesc(List.of(4L))).thenReturn(List.of(voided, paid));

        var payment = activity.payments(List.of(order)).get(4L);
        assertEquals(new BigDecimal("150.00"), payment.cashReceived());
        assertEquals(7L, payment.invoiceId());
    }

    private static OrderEntity order() {
        var order = new OrderEntity();
        order.setId(4L);
        order.setItems(List.of());
        return order;
    }

    private static CustomerSubscriptionEntity subscription(Long id, Long storeId) {
        var sold = new CustomerSubscriptionEntity();
        sold.setId(id);
        sold.setStoreId(storeId);
        sold.setPackageId(1L);
        sold.setBuyerCustomerId(100L);
        sold.setStatus("ACTIVE");
        sold.setEndDate(LocalDate.now().minusDays(1));
        return sold;
    }
}
