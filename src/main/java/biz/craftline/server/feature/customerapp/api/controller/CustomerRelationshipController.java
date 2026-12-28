package biz.craftline.server.feature.customerapp.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.customerapp.application.service.CustomerRelationshipService;
import biz.craftline.server.feature.customerapp.application.service.CustomerRelationshipService.*;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class CustomerRelationshipController {
    private final CustomerRelationshipService relationships;

    @GetMapping("/api/customers/{id}/overview")
    @RequirePermission("customer.read")
    public ResponseEntity<APIResponse<Overview>> vendorOverview(@PathVariable Long id) {
        return APIResponse.success(relationships.forVendor(id), "Customer overview");
    }

    @PostMapping("/api/customers/{id}/coupons")
    @RequirePermission("coupon.create")
    public ResponseEntity<APIResponse<Coupon>> issueCoupon(@PathVariable Long id, @RequestBody CouponInput input) {
        return APIResponse.success(relationships.issueCoupon(id, input), "Coupon issued");
    }

    @GetMapping("/api/customers/{id}/coupons/available")
    @RequirePermission("coupon.assign")
    public ResponseEntity<APIResponse<List<Offer>>> assignableOffers(@PathVariable Long id, @RequestParam Long storeId) {
        return APIResponse.success(relationships.assignableOffers(id, storeId), "Available coupons and promotions");
    }

    @PostMapping("/api/customers/{id}/coupons/assign")
    @RequirePermission("coupon.assign")
    public ResponseEntity<APIResponse<Coupon>> assignCoupon(@PathVariable Long id, @RequestBody AssignInput input) {
        return APIResponse.success(relationships.assignCoupon(id, input), "Coupon assigned");
    }

    @PostMapping("/api/customers/{id}/messages")
    @RequirePermission("customer.update")
    public ResponseEntity<APIResponse<Message>> vendorMessage(@PathVariable Long id, @RequestBody MessageInput input) {
        return APIResponse.success(relationships.vendorMessage(id, input), "Message sent");
    }

    @PostMapping("/api/customers/{id}/messages/read")
    @RequirePermission("customer.read")
    public ResponseEntity<APIResponse<Integer>> vendorRead(@PathVariable Long id, @RequestBody ReadInput input) {
        return APIResponse.success(relationships.vendorRead(id, input), "Messages read");
    }

    @GetMapping("/api/customer-messages/unread")
    @RequirePermission("customer.read")
    public ResponseEntity<APIResponse<List<Unread>>> vendorUnread() {
        return APIResponse.success(relationships.vendorUnread(), "Unread customer messages");
    }

    @GetMapping("/api/customer-app/messages/unread")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<Unread>>> customerUnread() {
        return APIResponse.success(relationships.customerUnread(), "Unread seller messages");
    }

    @PostMapping("/api/customer-app/sellers/{storeId}/messages/read")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<Integer>> customerRead(@PathVariable Long storeId, @RequestBody ReadInput input) {
        return APIResponse.success(relationships.customerRead(storeId, input), "Messages read");
    }

    @GetMapping("/api/customer-app/sellers/{storeId}/overview")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<Overview>> customerOverview(@PathVariable Long storeId) {
        return APIResponse.success(relationships.forCustomer(storeId), "Your activity with this seller");
    }

    @PostMapping("/api/customer-app/sellers/{storeId}/messages")
    @RequirePermission("customer.preferences")
    public ResponseEntity<APIResponse<Message>> customerMessage(@PathVariable Long storeId, @RequestBody MessageInput input) {
        return APIResponse.success(relationships.customerMessage(storeId, input), "Message sent");
    }

    @PutMapping("/api/customer-app/sellers/{storeId}/ratings")
    @RequirePermission("customer.preferences")
    public ResponseEntity<APIResponse<Rating>> rate(@PathVariable Long storeId, @RequestBody RatingInput input) {
        return APIResponse.success(relationships.rate(storeId, input), "Rating saved");
    }
}
