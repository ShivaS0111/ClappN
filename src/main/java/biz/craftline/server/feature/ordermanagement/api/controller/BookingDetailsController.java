package biz.craftline.server.feature.ordermanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.ordermanagement.api.mapper.BookingDetailsDTOMapper;
import biz.craftline.server.feature.ordermanagement.application.service.BookingDetailsNameEnricher;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.domain.service.BookingDetailsService;
import biz.craftline.server.util.APIResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/booking-details")
public class BookingDetailsController {
    private final BookingDetailsService bookingDetailsService;
    private final BookingDetailsNameEnricher bookingDetailsNameEnricher;

    public BookingDetailsController(BookingDetailsService bookingDetailsService,
                                    BookingDetailsNameEnricher bookingDetailsNameEnricher) {
        this.bookingDetailsService = bookingDetailsService;
        this.bookingDetailsNameEnricher = bookingDetailsNameEnricher;
    }

    private BookingDetailsDTO named(BookingDetails detail) {
        return bookingDetailsNameEnricher.enrich(BookingDetailsDTOMapper.toDTO(detail));
    }

    private List<BookingDetailsDTO> named(List<BookingDetails> details) {
        return bookingDetailsNameEnricher.enrichAll(details.stream()
                .map(BookingDetailsDTOMapper::toDTO)
                .collect(Collectors.toList()));
    }

    @GetMapping("/{id}/staff-available")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<Boolean>> assignedStaffAvailable(@PathVariable Long id) {
        BookingDetails booking = bookingDetailsService.getBookingDetails(id);
        if (booking == null) return APIResponse.error("Booking not found", HttpStatus.NOT_FOUND);
        return APIResponse.ok(booking.getStaffId() == null
                || bookingDetailsService.canAssignStaff(booking.getStoreId(), booking.getStaffId()));
    }

    @GetMapping("/store/{storeId}/staff/{staffId}/available")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<Boolean>> staffAvailable(@PathVariable Long storeId, @PathVariable Long staffId) {
        return APIResponse.ok(bookingDetailsService.canAssignStaff(storeId, staffId));
    }

    @GetMapping
    @Operation(summary = "Get all bookings")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getAllBookingDetails() {
        return APIResponse.success(named(bookingDetailsService.getAllBookingDetails()), "Bookings retrieved successfully");
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get booking by ID")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> getBookingDetails(@PathVariable Long id) {
        BookingDetails detail = bookingDetailsService.getBookingDetails(id);
        if (detail == null) {
            return APIResponse.error("Booking not found", HttpStatus.NOT_FOUND);
        }
        return APIResponse.success(named(detail), "Booking retrieved successfully");
    }

    @GetMapping("/store/{storeId}")
    @Operation(summary = "Get all bookings for a store")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getBookingsByStore(@PathVariable Long storeId) {
        return APIResponse.success(named(bookingDetailsService.getBookingsByStoreId(storeId)), "Store bookings retrieved successfully");
    }

    @GetMapping("/customer/{customerId}")
    @Operation(summary = "Get all bookings for a customer")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getBookingsByCustomer(@PathVariable Long customerId) {
        return APIResponse.success(named(bookingDetailsService.getBookingsByCustomerId(customerId)), "Customer bookings retrieved successfully");
    }

    @GetMapping("/store/{storeId}/status/{status}")
    @Operation(summary = "Get bookings by store and status")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getBookingsByStoreAndStatus(
            @PathVariable Long storeId, @PathVariable String status) {
        return APIResponse.success(named(bookingDetailsService.getBookingsByStoreAndStatus(storeId, status)), "Bookings retrieved successfully");
    }

    @GetMapping("/store/{storeId}/date-range")
    @Operation(summary = "Get bookings by store and date range")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getBookingsByStoreAndDateRange(
            @PathVariable Long storeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) Date endDate) {
        return APIResponse.success(named(bookingDetailsService.getBookingsByStoreAndDateRange(storeId, startDate, endDate)), "Bookings retrieved successfully");
    }

    @GetMapping("/staff/{staffId}")
    @Operation(summary = "Get bookings by staff member")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<BookingDetailsDTO>>> getBookingsByStaff(@PathVariable Long staffId) {
        return APIResponse.success(named(bookingDetailsService.getBookingsByStaffId(staffId)), "Staff bookings retrieved successfully");
    }

    @PostMapping
    @Operation(summary = "Create a new booking")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> addBookingDetails(@RequestBody BookingDetailsDTO dto) {
        BookingDetails detail = BookingDetailsDTOMapper.fromDTO(dto);
        BookingDetails saved = bookingDetailsService.addBookingDetails(detail);
        return APIResponse.success(named(saved), "Booking created successfully", HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a booking")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> updateBookingDetails(
            @PathVariable Long id, @RequestBody BookingDetailsDTO dto) {
        BookingDetails detail = BookingDetailsDTOMapper.fromDTO(dto);
        BookingDetails updated = bookingDetailsService.updateBookingDetails(id, detail);
        if (updated == null) {
            return APIResponse.error("Booking not found", HttpStatus.NOT_FOUND);
        }
        return APIResponse.success(named(updated), "Booking updated successfully");
    }

    @PutMapping("/{id}/package-staff")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> assignPackageStaff(
            @PathVariable Long id, @RequestBody java.util.Map<Long,Long> assignments) {
        return APIResponse.success(named(bookingDetailsService.assignPackageStaff(id, assignments)), "Package staff saved");
    }

    @PostMapping("/{id}/status")
    @Operation(summary = "Update booking status")
    @RequirePermission("booking.update")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> updateBookingStatus(
            @PathVariable Long id, @RequestParam String status) {
        BookingDetails updated = bookingDetailsService.updateBookingStatus(id, status);
        if (updated == null) {
            return APIResponse.error("Booking not found", HttpStatus.NOT_FOUND);
        }
        return APIResponse.success(named(updated), "Booking status updated to " + status);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a booking")
    @RequirePermission("booking.delete")
    public ResponseEntity<APIResponse<String>> deleteBookingDetails(@PathVariable Long id) {
        bookingDetailsService.deleteBookingDetails(id);
        return APIResponse.success("Booking deleted successfully");
    }
}

