package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.domain.model.Customer;
import biz.craftline.server.feature.customermanagement.domain.service.CustomerService;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Calendar;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingVisitServiceTest {

    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock CustomerService customerService;
    @Mock BookingDetailsRepository bookingDetailsRepository;
    @Mock biz.craftline.server.feature.capability.CapabilityEngine capabilities;
    @Mock biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability;
    @InjectMocks BookingVisitService service;

    @Test
    void rejectsHomeVisitWhenServiceIsStoreOnly() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("STORE");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        BookingDetails booking = new BookingDetails();
        booking.setServiceId(6L);
        booking.setLocationType("HOME");
        booking.setAddress("12 Lake Road");
        booking.setCustomerId(1L);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.validate(booking));
        assertEquals("This service is not offered as a home visit", error.getMessage());
    }

    @Test
    void rejectsOverlappingStaffSlot() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("BOTH");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        Customer customer = new Customer();
        customer.setPhone("9985820070");
        when(customerService.findById(1L)).thenReturn(Optional.of(customer));

        Calendar calendar = Calendar.getInstance();
        calendar.set(2027, Calendar.JANUARY, 6, 0, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);

        BookingDetailsEntity existing = new BookingDetailsEntity();
        existing.setId(9L);
        existing.setStoreId(1L);
        existing.setStaffId(2L);
        existing.setBookingStatus("CONFIRMED");
        existing.setAppointmentDate(calendar.getTime());
        existing.setAppointmentTime("16:00");
        existing.setDurationMinutes(30);
        when(bookingDetailsRepository.findByStaffId(2L)).thenReturn(List.of(existing));

        BookingDetails booking = new BookingDetails();
        booking.setStoreId(1L);
        booking.setCustomerId(1L);
        booking.setServiceId(6L);
        booking.setStaffId(2L);
        booking.setLocationType("HOME");
        booking.setAddress("12 Lake Road");
        booking.setAppointmentDate(calendar.getTime());
        booking.setAppointmentTime("16:15");
        booking.setDurationMinutes(30);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.validate(booking));
        assertEquals("This employee is already booked in that time slot", error.getMessage());
    }

    @Test
    void rejectsHomeVisitWithoutAddress() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("BOTH");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        BookingDetails booking = new BookingDetails();
        booking.setServiceId(6L);
        booking.setLocationType("HOME");
        booking.setCustomerId(1L);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.validate(booking));
        assertEquals("Home visits need an address", error.getMessage());
    }

    @Test
    void rejectsHomeVisitWithoutCustomerPhone() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("HOME");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        Customer customer = new Customer();
        customer.setPhone(" ");
        when(customerService.findById(1L)).thenReturn(Optional.of(customer));

        BookingDetails booking = new BookingDetails();
        booking.setServiceId(6L);
        booking.setLocationType("HOME");
        booking.setAddress("12 Lake Road");
        booking.setCustomerId(1L);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.validate(booking));
        assertEquals("Home visits need a customer phone number", error.getMessage());
    }

    @Test
    void acceptsOnlineBookingWithoutAddress() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("ONLINE");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        BookingDetails booking = new BookingDetails();
        booking.setServiceId(6L);
        booking.setLocationType("ONLINE");
        booking.setMeetingLink("  Join with the store link  ");

        service.validate(booking);

        assertEquals("ONLINE", booking.getLocationType());
        assertEquals("Join with the store link", booking.getMeetingLink());
        assertEquals(null, booking.getAddress());
    }

    @Test
    void rejectsOnlineBookingWhenServiceIsStoreOnly() {
        StoreOfferedServiceEntity offering = new StoreOfferedServiceEntity();
        offering.setId(6L);
        offering.setVisitLocation("STORE");
        when(servicesOfferedByStoreRepository.findById(6L)).thenReturn(Optional.of(offering));

        BookingDetails booking = new BookingDetails();
        booking.setServiceId(6L);
        booking.setLocationType("ONLINE");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.validate(booking));
        assertEquals("This service is not offered online", error.getMessage());
    }
}
