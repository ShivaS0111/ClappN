package biz.craftline.server.feature.customerapp.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.customerapp.application.service.CustomerCatalog;
import biz.craftline.server.feature.ordermanagement.application.service.CustomerDeliveryService;
import biz.craftline.server.feature.ordermanagement.application.service.CustomerPickupService;
import biz.craftline.server.feature.customerapp.api.dto.CustomerBookingRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerEmployeeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerRescheduleRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerSlotDTO;
import biz.craftline.server.feature.customerapp.application.service.CustomerAppService;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/customer-app")
@RequiredArgsConstructor
public class CustomerAppController {
    private final CustomerAppService customerAppService;
    private final CustomerCatalog catalog;
    private final CustomerPickupService pickup;
    private final CustomerDeliveryService delivery;
    private final biz.craftline.server.feature.ordermanagement.application.service.OrderPrescription prescriptions;

    @GetMapping("/shop")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<CustomerCatalog.Shop>> shop(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String area,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double maxDistanceKm) {
        var search = new biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage.Search(
                city, area, latitude, longitude, maxDistanceKm);
        return APIResponse.success(catalog.shop(search), "Your catalog and purchases");
    }

    @PutMapping("/sellers/{storeId}/rating")
    @RequirePermission("customer.preferences")
    public ResponseEntity<APIResponse<CustomerCatalog.Seller>> rate(@PathVariable Long storeId,
            @RequestBody CustomerCatalog.Rating rating) {
        return APIResponse.success(catalog.rate(storeId, rating), "Rating saved");
    }

    @PostMapping("/prescription-file")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<Map<String, String>>> prescriptionFile(
            @RequestParam Long storeId, @RequestParam("file") MultipartFile file) {
        catalog.requireLink(storeId);
        try {
            return APIResponse.success(Map.of("url", prescriptions.store(storeId, file)), "Prescription uploaded");
        } catch (IllegalArgumentException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (IOException e) {
            return APIResponse.error("Prescription upload failed", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/pickup/cart")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<CustomerPickupService.Confirmation>> cart(
            @RequestBody CustomerPickupService.Cart cart) {
        return APIResponse.success(pickup.placeCart(cart), "Pickup order placed");
    }

    @PutMapping("/wishlist")
    @RequirePermission("customer.preferences")
    public ResponseEntity<APIResponse<Boolean>> wishlist(@RequestBody CustomerCatalog.Key key, @RequestParam boolean save) {
        return APIResponse.success(catalog.wishlist(key, save), "Wishlist updated");
    }

    @PostMapping("/pickup")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<CustomerPickupService.Confirmation>> pickup(@RequestBody CustomerPickupService.Request request) {
        return APIResponse.success(pickup.place(request), "Pickup order placed");
    }

    @PostMapping("/delivery/cart")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<CustomerDeliveryService.Confirmation>> deliveryCart(
            @RequestBody CustomerDeliveryService.Cart cart) {
        return APIResponse.success(delivery.placeCart(cart), "Delivery order placed");
    }

    @PostMapping("/delivery")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<CustomerDeliveryService.Confirmation>> delivery(
            @RequestBody CustomerDeliveryService.Request request) {
        return APIResponse.success(delivery.place(request), "Delivery order placed");
    }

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
            @RequestParam(required = false) Integer durationMinutes,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) List<Long> addOnIds) {
        return APIResponse.success(customerAppService.slots(storeId, date, durationMinutes, serviceId, addOnIds), "Free slots retrieved");
    }

    @GetMapping("/add-ons")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<biz.craftline.server.feature.sharedops.StaffAvailabilityService.AddOn>>> addOns(
            @RequestParam Long storeId, @RequestParam Long serviceId) {
        return APIResponse.success(customerAppService.addOns(storeId, serviceId), "Service add-ons");
    }

    @GetMapping("/employees")
    @RequirePermission("booking.read")
    public ResponseEntity<APIResponse<List<CustomerEmployeeDTO>>> employees(
            @RequestParam Long storeId,
            @RequestParam String date,
            @RequestParam String time,
            @RequestParam(required = false) Integer durationMinutes,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) List<Long> addOnIds) {
        return APIResponse.success(customerAppService.employees(storeId, date, time, durationMinutes, serviceId, addOnIds), "Free employees retrieved");
    }

    @PostMapping("/bookings")
    @RequirePermission("booking.create")
    public ResponseEntity<APIResponse<BookingDetailsDTO>> book(@RequestBody CustomerBookingRequest request) {
        return APIResponse.success(customerAppService.book(request), "Booking created");
    }

    @PutMapping("/bookings/{id}/feedback")
    public ResponseEntity<APIResponse<CustomerHomeDTO.VisitFeedback>> feedback(
            @PathVariable Long id, @RequestBody CustomerHomeDTO.VisitFeedback feedback) {
        return APIResponse.success(customerAppService.saveFeedback(id, feedback), "Visit feedback saved");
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
