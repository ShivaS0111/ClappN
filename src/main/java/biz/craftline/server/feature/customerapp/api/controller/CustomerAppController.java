package biz.craftline.server.feature.customerapp.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.customerapp.api.dto.CustomerBookingRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerEmployeeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerRescheduleRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerSlotDTO;
import biz.craftline.server.feature.customerapp.application.service.CustomerAppService;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/customer-app")
@RequiredArgsConstructor
public class CustomerAppController {
    private final CustomerAppService customerAppService;

    @GetMapping("/home")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<CustomerHomeDTO>> home() {
        return APIResponse.success(customerAppService.home(), "Customer home retrieved");
    }

    @GetMapping("/slots")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<CustomerSlotDTO>>> slots(
            @RequestParam Long storeId,
            @RequestParam String date,
            @RequestParam(required = false) Integer durationMinutes) {
        return APIResponse.success(customerAppService.slots(storeId, date, durationMinutes), "Free slots retrieved");
    }

    @GetMapping("/employees")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<CustomerEmployeeDTO>>> employees(
            @RequestParam Long storeId,
            @RequestParam String date,
            @RequestParam String time,
            @RequestParam(required = false) Integer durationMinutes) {
        return APIResponse.success(customerAppService.employees(storeId, date, time, durationMinutes), "Free employees retrieved");
    }

    @PostMapping("/bookings")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> book(@RequestBody CustomerBookingRequest request) {
        return APIResponse.success(customerAppService.book(request), "Booking created");
    }

    @PostMapping("/bookings/{id}/cancel")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> cancel(@PathVariable Long id) {
        return APIResponse.success(customerAppService.cancel(id), "Booking cancelled");
    }

    @PutMapping("/bookings/{id}/reschedule")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> reschedule(
            @PathVariable Long id, @RequestBody CustomerRescheduleRequest request) {
        return APIResponse.success(customerAppService.reschedule(id, request), "Booking rescheduled");
    }
}
