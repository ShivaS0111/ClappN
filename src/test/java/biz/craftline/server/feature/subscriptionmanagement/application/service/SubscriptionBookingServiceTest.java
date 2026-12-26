package biz.craftline.server.feature.subscriptionmanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionEntitlementRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionVisitRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionBookingServiceTest {

    @Mock CustomerSubscriptionRepository subscriptionRepository;
    @Mock CustomerSubscriptionSeatRepository seatRepository;
    @Mock CustomerSubscriptionEntitlementRepository entitlementRepository;
    @Mock CustomerSubscriptionVisitRepository visitRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @InjectMocks SubscriptionBookingService service;

    @Test
    void acceptsIncludedHomeServiceWhenVisitsRemain() {
        CustomerSubscriptionEntity sold = new CustomerSubscriptionEntity();
        sold.setId(3L);
        sold.setStoreId(1L);
        sold.setStatus("ACTIVE");
        sold.setStartDate(LocalDate.now().minusDays(1));
        sold.setEndDate(LocalDate.now().plusDays(10));

        CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
        seat.setId(9L);
        seat.setCustomerId(4L);
        seat.setSubscription(sold);

        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(7L);
        offering.setStoreId(1L);

        CustomerSubscriptionEntitlementEntity entitlement = new CustomerSubscriptionEntitlementEntity();
        entitlement.setUnlimited(false);
        entitlement.setRemainingVisits(2);
        entitlement.setStoreServiceId(7L);

        when(seatRepository.findById(9L)).thenReturn(Optional.of(seat));
        when(servicesOfferedByStoreRepository.findById(7L)).thenReturn(Optional.of(offering));
        when(entitlementRepository.findBySubscription_IdAndStoreServiceId(3L, 7L)).thenReturn(Optional.of(entitlement));
        when(visitRepository.findBySubscriptionIdAndStoreServiceIdAndStatus(3L, 7L, "RESERVED")).thenReturn(List.of());

        BookingDetails booking = new BookingDetails();
        booking.setStoreId(1L);
        booking.setCustomerId(4L);
        booking.setServiceId(7L);
        booking.setSubscriptionSeatId(9L);
        booking.setLocationType("HOME");

        service.validateNewBooking(booking);
        assertEquals(3L, booking.getSubscriptionId());
        assertEquals("HOME", booking.getLocationType());
    }

    @Test
    void acceptsIncludedInStoreServiceWhenVisitsRemain() {
        CustomerSubscriptionEntity sold = new CustomerSubscriptionEntity();
        sold.setId(3L);
        sold.setStoreId(1L);
        sold.setStatus("ACTIVE");
        sold.setStartDate(LocalDate.now().minusDays(1));
        sold.setEndDate(LocalDate.now().plusDays(10));

        CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
        seat.setId(9L);
        seat.setCustomerId(4L);
        seat.setSubscription(sold);

        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(7L);
        offering.setStoreId(1L);

        CustomerSubscriptionEntitlementEntity entitlement = new CustomerSubscriptionEntitlementEntity();
        entitlement.setUnlimited(false);
        entitlement.setRemainingVisits(2);
        entitlement.setStoreServiceId(7L);

        when(seatRepository.findById(9L)).thenReturn(Optional.of(seat));
        when(servicesOfferedByStoreRepository.findById(7L)).thenReturn(Optional.of(offering));
        when(entitlementRepository.findBySubscription_IdAndStoreServiceId(3L, 7L)).thenReturn(Optional.of(entitlement));
        when(visitRepository.findBySubscriptionIdAndStoreServiceIdAndStatus(3L, 7L, "RESERVED")).thenReturn(List.of());

        BookingDetails booking = new BookingDetails();
        booking.setStoreId(1L);
        booking.setCustomerId(4L);
        booking.setServiceId(7L);
        booking.setSubscriptionSeatId(9L);
        booking.setLocationType("STORE");

        service.validateNewBooking(booking);
        assertEquals(3L, booking.getSubscriptionId());
        assertEquals("STORE", booking.getLocationType());
    }
}
