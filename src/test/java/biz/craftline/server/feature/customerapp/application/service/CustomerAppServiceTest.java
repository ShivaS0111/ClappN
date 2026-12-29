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
    @Mock org.springframework.jdbc.core.JdbcTemplate jdbc;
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
    @Mock CustomerCatalog catalog;
    @Mock biz.craftline.server.feature.customermanagement.infra.mapper.CustomerEntityMapper customerMapper;
    @InjectMocks CustomerAppService service;

    @Test
    void packageWindowComesFromTheSameCompletedVisitOrCurrentServices() {
        var request = new CustomerBookingRequest();
        var seat = seat(2L, 1L);
        request.setServiceIds(List.of(6L, 7L));
        when(jdbc.queryForList(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(Long.class),
                org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq(6L))).thenReturn(List.of(45L));
        assertEquals(75, service.packageMinutes(request, seat));
        request.setPreviousBookingId(22L);
        var prior = new BookingDetailsEntity();
        prior.setId(22L);
        prior.setStoreId(1L);
        prior.setCustomerId(1L);
        prior.setSubscriptionSeatId(2L);
        prior.setBookingStatus("SERVICE_COMPLETED");
        prior.setDurationMinutes(60);
        when(bookingDetailsRepository.findById(22L)).thenReturn(Optional.of(prior));
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        when(bookingServiceRepository.findByBookingIdOrderById(22L)).thenReturn(request.getServiceIds().stream().map(id -> {
            var row = new biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity();
            row.setStoreServiceId(id);
            return row;
        }).toList());
        assertEquals(60, service.packageMinutes(request, seat));
        assertThrows(IllegalArgumentException.class, () -> service.packageMinutes(request, seat(3L, 1L)));
        prior.setBookingStatus("CANCELLED");
        assertThrows(IllegalArgumentException.class, () -> service.packageMinutes(request, seat));
        prior.setBookingStatus("SERVICE_COMPLETED");
        request.setServiceIds(List.of(7L));
        assertThrows(IllegalArgumentException.class, () -> service.packageMinutes(request, seat));
    }

    @Test
    void onlyTheCustomerCanRateACompletedVisit() {
        var booking = new BookingDetailsEntity();
        booking.setCustomerId(1L);
        when(bookingDetailsRepository.findById(22L)).thenReturn(java.util.Optional.of(booking));
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        var input = new biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO.VisitFeedback(4, " Great ");
        booking.setBookingStatus("SERVICE_COMPLETED");
        assertThrows(AccessDeniedException.class, () -> service.saveFeedback(22L, input));
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        for (String status : List.of("CANCELLED", "BOOKING_PLACED", "CUSTOMER_NO_SHOW")) {
            booking.setBookingStatus(status);
            assertThrows(IllegalArgumentException.class, () -> service.saveFeedback(22L, input));
        }
        booking.setBookingStatus("SESSION_COMPLETED");
        assertThrows(IllegalArgumentException.class, () -> service.saveFeedback(22L,
                new biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO.VisitFeedback(6, null)));
        assertThrows(IllegalArgumentException.class, () -> service.saveFeedback(22L,
                new biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO.VisitFeedback(3, "x".repeat(1001))));
        org.mockito.Mockito.verifyNoInteractions(jdbc);
        assertEquals("Great", service.saveFeedback(22L, input).comment());
    }

    @Test
    void membershipBalancesAreSharedButVisitReferencesArePersonal() {
        var sold = new CustomerSubscriptionEntity();
        sold.setId(10L);
        sold.setPreviousSubscriptionId(9L);
        sold.setStoreId(1L);
        sold.setPackageId(2L);
        sold.setStatus("ACTIVE");
        sold.setEndDate(java.time.LocalDate.now().minusDays(1));
        var seat = new CustomerSubscriptionSeatEntity();
        seat.setId(4L);
        seat.setSubscription(sold);
        when(securityContextService.getCurrentUserId()).thenReturn(7L);
        when(seatRepository.findByUserId(7L)).thenReturn(List.of(seat));
        var item = new biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity();
        item.setStoreServiceId(3L);
        item.setRemainingVisits(4);
        item.setVisitQuota(5);
        item.setUnlimited(false);
        when(entitlementRepository.findBySubscription_Id(10L)).thenReturn(List.of(item));
        when(visitRepository.findBySubscriptionId(10L)).thenReturn(List.of(
                visit(4L, 50L, "CONSUMED"), visit(5L, 51L, "RESERVED"), visit(4L, 52L, "RESTORED")));
        var term = service.home().getSubscriptions().get(0);
        assertEquals("EXPIRED", term.getStatus());
        assertEquals(null, term.getPreviousSubscriptionId());
        assertEquals(List.of(50L,52L), term.getHistory().stream().map(e -> e.bookingId()).toList());
        var counts = term.getVisits().get(0);
        assertEquals(1, counts.getUsedVisits());
        assertEquals(1, counts.getReservedVisits());
        assertEquals(3, counts.getAvailableVisits());
    }

    private biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionVisitEntity visit(
            long seat, long booking, String status) {
        var row = new biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionVisitEntity();
        row.setSeatId(seat);
        row.setBookingId(booking);
        row.setStoreServiceId(3L);
        row.setStatus(status);
        return row;
    }

    private StoreEntity staffedStore() {
        StoreEntity store = new StoreEntity();
        store.setId(1L);
        store.setCustomerMayChooseEmployee(true);
        store.setCustomerCancelHours(2);
        var employee = biz.craftline.server.feature.membership.infra.entity.MembershipEntity.builder().id(7L).build();
        when(membershipRepository.findBookableStaff(1L)).thenReturn(List.of(employee));
        when(scheduling.window(1L)).thenReturn(new biz.craftline.server.feature.sharedops.StoreHours.Window(
                LocalTime.of(9, 0), LocalTime.of(18, 0)));

        when(bookingDetailsNameEnricher.enrich(any())).thenAnswer(invocation -> invocation.getArgument(0));
        return store;
    }

    @Test
    void catalogBookingKeepsTheChosenEmployee() {
        StoreEntity store = staffedStore();
        when(storeRepository.lockSalesStatus(1L)).thenReturn(1);
        when(catalog.requireServiceCustomer(1L, 6L, null)).thenReturn(new CustomerCatalog.Link(customer(1L, 10L), store));
        when(catalog.requireOffer(store, "SERVICE", 6L)).thenReturn(new CustomerCatalog.Offer(
                new CustomerCatalog.Key(1L, "SERVICE", 6L), "Cut", null, "West", null, "INR", 100.0, "STORE", 60,
                true, false, 6L, "Cut", "Shop", null, List.of(), List.of(), false, false, true, null, null, true, false, 0.0, List.of(), null, false, List.of()));
        LocalDate day = LocalDate.now().plusDays(2);
        when(staffAvailability.canWork(1L, 7L, day, LocalTime.of(11, 0), 60, List.of(6L))).thenReturn(true);
        when(bookingVisitService.isStaffFree(any())).thenReturn(true);
        CustomerBookingRequest request = new CustomerBookingRequest();
        request.setStoreId(1L);
        request.setServiceIds(List.of(6L));
        request.setAppointmentDate(day.toString());
        request.setAppointmentTime("11:00");
        request.setLocationType("STORE");
        request.setStaffId(7L);
        var price = new java.math.BigDecimal("150.00");
        when(staffAvailability.pricesForStaff(1L, 7L)).thenReturn(java.util.Map.of(6L, price));
        org.mockito.Mockito.doAnswer(invocation -> {
            BookingDetailsEntity row = invocation.getArgument(0);
            row.setId(30L);
            return row;
        }).when(bookingDetailsRepository).save(any());

        assertEquals(7L, service.book(request).getStaffId());
        verify(bookingServiceRepository).save(org.mockito.ArgumentMatchers.argThat(row -> price.equals(row.getStaffPrice())));
        verify(staffAvailability).requireWork(1L, 7L, day, LocalTime.of(11, 0), 60, List.of(6L));
    }

    @Test
    void rescheduleKeepsAFreeEmployeeAndReleasesABusyOne() {
        when(bookingDetailsRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        StoreEntity store = staffedStore();
        when(securityContextService.getCurrentUserId()).thenReturn(10L);
        when(customerRepository.findByUserId(10L)).thenReturn(List.of(customer(1L, 10L)));
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        LocalDate day = LocalDate.now().plusDays(2);
        BookingDetailsEntity booking = new BookingDetailsEntity();
        booking.setId(23L);
        booking.setStoreId(1L);
        booking.setCustomerId(1L);
        booking.setServiceId(6L);
        booking.setStaffId(7L);
        booking.setDurationMinutes(60);
        booking.setLocationType("STORE");
        booking.setBookingStatus("BOOKING_PLACED");
        booking.setAppointmentDate(Date.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        booking.setAppointmentTime("10:00");
        when(bookingDetailsRepository.findById(23L)).thenReturn(Optional.of(booking));
        var request = new biz.craftline.server.feature.customerapp.api.dto.CustomerRescheduleRequest();
        request.setAppointmentDate(day.toString());
        request.setAppointmentTime("11:00");
        when(staffAvailability.canWork(1L, 7L, day, LocalTime.of(11, 0), 60, List.of(6L))).thenReturn(true);
        when(bookingVisitService.isStaffFree(any())).thenReturn(true);

        service.reschedule(23L, request);
        assertEquals(7L, booking.getStaffId());

        request.setAppointmentTime("12:00");
        service.reschedule(23L, request);
        assertEquals(null, booking.getStaffId());
    }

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
