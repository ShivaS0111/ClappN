package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.domain.model.Customer;
import biz.craftline.server.feature.customermanagement.domain.service.CustomerService;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookingVisitService {
    private static boolean blocks(String status) {
        return biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.blocksSlot(status);
    }

    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final CapabilityEngine capabilities;
    private final CustomerService customerService;
    private final BookingDetailsRepository bookingDetailsRepository;
    private final biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability;

    public void validate(BookingDetails booking) {
        validate(booking, null);
    }

    // Self-service bookings already have a verified customer. Do not require staff workspace access.
    public void validate(BookingDetails booking, Customer linkedCustomer) {
        if (booking == null) {
            throw new IllegalArgumentException("Booking is required");
        }
        String location = VisitLocations.normalizeBooking(booking.getLocationType());
        capabilities.checkBooking(booking.getStoreId(), location, booking.getDurationMinutes());
        booking.setLocationType(location);
        List<Long> serviceIds = booking.getServiceIds() == null || booking.getServiceIds().isEmpty()
                ? (booking.getServiceId() == null ? List.of() : List.of(booking.getServiceId()))
                : booking.getServiceIds();
        if (serviceIds.isEmpty()) {
            throw new IllegalArgumentException("Select at least one service");
        }
        for (Long serviceId : serviceIds) {
            StoreOfferedServiceEntity offering = servicesOfferedByStoreRepository.findById(serviceId)
                    .orElseThrow(() -> new IllegalArgumentException("Service is not offered by this store"));
            if (!VisitLocations.supports(offering.getVisitLocation(), location)) {
                throw new IllegalArgumentException("HOME".equals(location)
                        ? "This service is not offered as a home visit"
                        : "ONLINE".equals(location)
                        ? "This service is not offered online"
                        : "This service is not offered in store");
            }
        }
        booking.setMeetingLink(VisitLocations.normalizeMeetingLink(booking.getMeetingLink()));
        if (!"HOME".equals(location)) {
            booking.setAddress(null);
        }
        if ("HOME".equals(location)) {
            if (booking.getAddress() == null || booking.getAddress().isBlank()) {
                throw new IllegalArgumentException("Home visits need an address");
            }
            if (booking.getCustomerId() == null) {
                throw new IllegalArgumentException("Customer not found");
            }
            Customer customer = linkedCustomer != null ? linkedCustomer : customerService.findById(booking.getCustomerId())
                    .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
            if (linkedCustomer != null && !booking.getCustomerId().equals(customer.getId())) {
                throw new IllegalArgumentException("Customer mismatch");
            }
            if (customer.getPhone() == null || customer.getPhone().isBlank()) {
                throw new IllegalArgumentException("Home visits need a customer phone number");
            }
        }
        if (booking.getStaffId() != null && booking.getAppointmentDate() != null
                && booking.getAppointmentTime() != null && !booking.getAppointmentTime().isBlank()) {
            int duration = booking.getDurationMinutes() == null || booking.getDurationMinutes() < 1
                    ? 30 : booking.getDurationMinutes();
            staffAvailability.requireWork(booking.getStoreId(), booking.getStaffId(), toLocalDate(booking.getAppointmentDate()),
                    parseTime(booking.getAppointmentTime()), duration, serviceIds);
        }
        rejectOverlap(booking);
    }

    public boolean isStaffFree(BookingDetails booking) {
        try {
            rejectOverlap(booking);
            return true;
        } catch (IllegalArgumentException taken) {
            return false;
        }
    }

    private void rejectOverlap(BookingDetails booking) {
        if (booking.getStaffId() == null || booking.getAppointmentDate() == null
                || booking.getAppointmentTime() == null || booking.getAppointmentTime().isBlank()) {
            return;
        }
        LocalDate date = toLocalDate(booking.getAppointmentDate());
        LocalTime start = parseTime(booking.getAppointmentTime());
        int duration = booking.getDurationMinutes() == null || booking.getDurationMinutes() < 1
                ? 30 : booking.getDurationMinutes();
        LocalTime end = start.plusMinutes(duration);
        for (BookingDetailsEntity existing : bookingDetailsRepository.findByStaffId(booking.getStaffId())) {
            if (booking.getId() != null && Objects.equals(existing.getId(), booking.getId())) {
                continue;
            }
            if (!Objects.equals(existing.getStoreId(), booking.getStoreId())) {
                continue;
            }
            if (existing.getBookingStatus() == null || !blocks(existing.getBookingStatus())) {
                continue;
            }
            if (existing.getAppointmentDate() == null || existing.getAppointmentTime() == null) {
                continue;
            }
            if (!date.equals(toLocalDate(existing.getAppointmentDate()))) {
                continue;
            }
            LocalTime existingStart = parseTime(existing.getAppointmentTime());
            int existingDuration = existing.getDurationMinutes() == null || existing.getDurationMinutes() < 1
                    ? 30 : existing.getDurationMinutes();
            LocalTime existingEnd = existingStart.plusMinutes(existingDuration);
            if (start.isBefore(existingEnd) && existingStart.isBefore(end)) {
                throw new IllegalArgumentException("This employee is already booked in that time slot");
            }
        }
    }

    private LocalDate toLocalDate(Date value) {
        return value.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private LocalTime parseTime(String value) {
        String trimmed = value.trim();
        if (trimmed.length() >= 5) {
            return LocalTime.parse(trimmed.substring(0, 5));
        }
        throw new IllegalArgumentException("Appointment time is required");
    }
}
