package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.customerapp.api.dto.CustomerBookingRequest;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.ordermanagement.application.service.BookingDetailsNameEnricher;
import biz.craftline.server.feature.ordermanagement.application.service.BookingVisitService;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.subscriptionmanagement.application.service.SubscriptionBookingService;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionEntitlementRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionVisitRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerAppServiceTest {

    @Mock SecurityContextService securityContextService;
    @Mock CustomerRepository customerRepository;
    @Mock CustomerSubscriptionSeatRepository seatRepository;
    @Mock CustomerSubscriptionEntitlementRepository entitlementRepository;
    @Mock CustomerSubscriptionVisitRepository visitRepository;
    @Mock StoreSubscriptionPackageRepository packageRepository;
    @Mock StoreRepository storeRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock MembershipRepository membershipRepository;
    @Mock BookingDetailsRepository bookingDetailsRepository;
    @Mock BookingServiceRepository bookingServiceRepository;
    @Mock BookingDetailsNameEnricher bookingDetailsNameEnricher;
    @Mock SubscriptionBookingService subscriptionBookingService;
    @Mock biz.craftline.server.feature.capability.CapabilityEngine capabilities;
    @Mock BookingVisitService bookingVisitService;
    @Mock biz.craftline.server.feature.sharedops.SchedulingService scheduling;
    @Mock biz.craftline.server.feature.sharedops.CustomerNoticeService notices;
    @Mock biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability;
    @InjectMocks CustomerAppService service;

    @Test
    void rejectsBookingForAnotherCustomersSeat() {
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        CustomerSubscriptionSeatEntity seat = seat(2L, 99L);
        when(seatRepository.findById(2L)).thenReturn(Optional.of(seat));
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));

        CustomerBookingRequest request = new CustomerBookingRequest();
        request.setSubscriptionSeatId(2L);
        request.setServiceIds(List.of(6L));
        request.setAppointmentDate("2027-01-12");
        request.setAppointmentTime("11:00");
        request.setLocationType("STORE");

        AccessDeniedException error = assertThrows(AccessDeniedException.class, () -> service.book(request));
        assertEquals("This subscription belongs to another customer", error.getMessage());
        verify(bookingDetailsRepository, never()).save(any());
    }

    @Test
    void cancelRestoresReservedVisitInsideWindow() {
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(20L);
        booking.setStoreId(1L);
        booking.setCustomerId(1L);
        booking.setBookingStatus("PENDING");
        booking.setAppointmentDate(Date.from(LocalDate.now().plusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant()));
        booking.setAppointmentTime("11:00");
        when(bookingDetailsRepository.findById(20L)).thenReturn(Optional.of(booking));
        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setCustomerCancelHours(2);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        when(bookingDetailsRepository.save(booking)).thenReturn(booking);
        when(bookingServiceRepository.findByBookingIdOrderById(20L)).thenReturn(List.of());
        when(bookingDetailsNameEnricher.enrich(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.cancel(20L);

        assertEquals("CANCELLED", booking.getBookingStatus());
        verify(subscriptionBookingService).onStatusChange(20L, "CANCELLED");
    }

    @Test
    void rejectsCustomerCancelOfPrepaidBooking() {
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(22L);
        booking.setStoreId(1L);
        booking.setCustomerId(1L);
        booking.setOrderItemId(5L);
        booking.setBookingStatus("BOOKING_PLACED");
        booking.setAppointmentDate(Date.from(LocalDate.now().plusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant()));
        booking.setAppointmentTime("11:00");
        when(bookingDetailsRepository.findById(22L)).thenReturn(Optional.of(booking));
        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setCustomerCancelHours(2);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.cancel(22L));
        assertEquals("This booking is prepaid. Contact the store to cancel it and get a refund.", error.getMessage());
        assertEquals("BOOKING_PLACED", booking.getBookingStatus());
        verify(bookingDetailsRepository, never()).save(any());
    }

    @Test
    void rejectsCancelInsideClosedWindow() {
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(21L);
        booking.setStoreId(1L);
        booking.setCustomerId(1L);
        booking.setBookingStatus("PENDING");
        booking.setAppointmentDate(Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()));
        booking.setAppointmentTime(LocalTime.now().plusMinutes(30).toString().substring(0, 5));
        when(bookingDetailsRepository.findById(21L)).thenReturn(Optional.of(booking));
        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setCustomerCancelHours(2);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.cancel(21L));
        assertEquals("This booking can no longer be changed", error.getMessage());
        verify(subscriptionBookingService, never()).onStatusChange(any(), any());
    }

    private CustomerEntity customer(Long id, Long userId) {
        CustomerEntity customer = new CustomerEntity();
        customer.setId(id);
        customer.setUserId(userId);
        customer.setFirstName("Ramu");
        return customer;
    }

    private CustomerSubscriptionSeatEntity seat(Long id, Long customerId) {
        CustomerSubscriptionEntity sold = new CustomerSubscriptionEntity();
        sold.setId(2L);
        sold.setStoreId(1L);
        CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
        seat.setId(id);
        seat.setCustomerId(customerId);
        seat.setSubscription(sold);
        return seat;
    }
}
