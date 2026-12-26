package biz.craftline.server.feature.subscriptionmanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.AssignSeatRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CreateCustomerLoginRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CustomerLoginDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CustomerSubscriptionDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SellSubscriptionRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.StoreCustomerSettingsDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SubscriptionPackageDTO;
import biz.craftline.server.feature.subscriptionmanagement.application.service.CustomerLoginService;
import biz.craftline.server.feature.subscriptionmanagement.application.service.StoreSubscriptionService;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/store-subscriptions")
@RequiredArgsConstructor
public class StoreSubscriptionController {
    private final StoreSubscriptionService storeSubscriptionService;
    private final CustomerLoginService customerLoginService;

    @GetMapping("/packages/store/{storeId}")
    @RequirePermission("subscription.read")
    public ResponseEntity<APIResponse<List<SubscriptionPackageDTO>>> listPackages(@PathVariable Long storeId) {
        return APIResponse.success(storeSubscriptionService.listPackages(storeId), "Subscription packages retrieved");
    }

    @GetMapping("/packages/{id}")
    @RequirePermission("subscription.read")
    public ResponseEntity<APIResponse<SubscriptionPackageDTO>> getPackage(@PathVariable Long id) {
        return APIResponse.success(storeSubscriptionService.getPackage(id), "Subscription package retrieved");
    }

    @PostMapping("/packages")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<SubscriptionPackageDTO>> createPackage(@RequestBody SubscriptionPackageDTO dto) {
        dto.setId(null);
        return APIResponse.success(storeSubscriptionService.savePackage(dto), "Subscription package created");
    }

    @PutMapping("/packages/{id}")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<SubscriptionPackageDTO>> updatePackage(
            @PathVariable Long id, @RequestBody SubscriptionPackageDTO dto) {
        dto.setId(id);
        return APIResponse.success(storeSubscriptionService.savePackage(dto), "Subscription package updated");
    }

    @PostMapping("/packages/{id}/active")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<SubscriptionPackageDTO>> setActive(
            @PathVariable Long id, @RequestParam boolean active) {
        return APIResponse.success(storeSubscriptionService.setPackageActive(id, active), "Subscription package updated");
    }

    @GetMapping("/store/{storeId}")
    @RequirePermission("subscription.read")
    public ResponseEntity<APIResponse<List<CustomerSubscriptionDTO>>> listSold(@PathVariable Long storeId) {
        return APIResponse.success(storeSubscriptionService.listSold(storeId), "Subscriptions retrieved");
    }

    @GetMapping("/{id}")
    @RequirePermission("subscription.read")
    public ResponseEntity<APIResponse<CustomerSubscriptionDTO>> getSold(@PathVariable Long id) {
        return APIResponse.success(storeSubscriptionService.getSold(id), "Subscription retrieved");
    }

    @PostMapping("/sell")
    @RequirePermission("subscription.create")
    public ResponseEntity<APIResponse<CustomerSubscriptionDTO>> sell(@RequestBody SellSubscriptionRequest request) {
        return APIResponse.success(storeSubscriptionService.sell(request), "Subscription sold");
    }

    @PostMapping("/{id}/renew")
    @RequirePermission("subscription.create")
    public ResponseEntity<APIResponse<CustomerSubscriptionDTO>> renew(
            @PathVariable Long id, @RequestBody SellSubscriptionRequest request) {
        request.setPreviousSubscriptionId(id);
        return APIResponse.success(storeSubscriptionService.sell(request), "Subscription renewed");
    }

    @PostMapping("/{id}/seats")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<CustomerSubscriptionDTO>> addSeat(
            @PathVariable Long id, @RequestBody AssignSeatRequest request) {
        return APIResponse.success(storeSubscriptionService.addSeat(id, request.getCustomerId()), "Seat added");
    }

    @PutMapping("/{id}/seats/{seatId}")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<CustomerSubscriptionDTO>> assignSeat(
            @PathVariable Long id, @PathVariable Long seatId, @RequestBody AssignSeatRequest request) {
        return APIResponse.success(storeSubscriptionService.assignSeat(id, seatId, request.getCustomerId()), "Seat updated");
    }

    @PostMapping("/{id}/seats/{seatId}/login")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<CustomerLoginDTO>> createLogin(
            @PathVariable Long id, @PathVariable Long seatId, @RequestBody CreateCustomerLoginRequest request) {
        return APIResponse.success(customerLoginService.createLogin(id, seatId, request), "Customer login created");
    }

    @GetMapping("/store/{storeId}/customer-settings")
    @RequirePermission("subscription.read")
    public ResponseEntity<APIResponse<StoreCustomerSettingsDTO>> getCustomerSettings(@PathVariable Long storeId) {
        return APIResponse.success(customerLoginService.getSettings(storeId), "Customer booking settings retrieved");
    }

    @PutMapping("/store/{storeId}/customer-settings")
    @RequirePermission("subscription.manage")
    public ResponseEntity<APIResponse<StoreCustomerSettingsDTO>> saveCustomerSettings(
            @PathVariable Long storeId, @RequestBody StoreCustomerSettingsDTO request) {
        return APIResponse.success(customerLoginService.saveSettings(storeId, request), "Customer booking settings saved");
    }
}
