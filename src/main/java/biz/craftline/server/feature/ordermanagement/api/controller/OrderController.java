package biz.craftline.server.feature.ordermanagement.api.controller;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;
import biz.craftline.server.config.security.SecurityContextService;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.ordermanagement.api.dto.CashReceiptRequest;
import biz.craftline.server.feature.ordermanagement.api.dto.OrderDTO;
import biz.craftline.server.feature.ordermanagement.api.mapper.OrderDTOMapper;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.util.APIResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import biz.craftline.server.feature.businessstore.domain.service.StoreService;

/**
 * REST controller for managing orders in the order management feature.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orderService;
    private final StoreService storeService;
    private final SecurityContextService security;

    private final CapabilityEngine capabilities;
    private final biz.craftline.server.feature.ordermanagement.application.service.OrderPrescription prescriptions;

    public OrderController(OrderService orderService, StoreService storeService, SecurityContextService security,
                           CapabilityEngine capabilities,
                           biz.craftline.server.feature.ordermanagement.application.service.OrderPrescription prescriptions) {
        this.capabilities = capabilities;
        this.prescriptions = prescriptions;
        this.orderService = orderService;
        this.storeService = storeService;
        this.security = security;
    }

    @GetMapping("/store/{storeId}/active")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<Boolean>> active(@PathVariable Long storeId) {
        return APIResponse.ok(orderService.isStoreActive(storeId));
    }

    @GetMapping("/store/{storeId}/prescription")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<Map<String, Boolean>>> prescription(@PathVariable Long storeId) {
        security.validateStoreAccess(storeId);
        return APIResponse.ok(Map.of("enabled", prescriptions.enabled(storeId)));
    }

    @GetMapping("/store/{storeId}/credit")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<Map<String, Boolean>>> credit(@PathVariable Long storeId) {
        security.validateStoreAccess(storeId);
        return APIResponse.ok(Map.of("enabled", capabilities.store(storeId).enabled(Capability.CREDIT)));
    }

    @PostMapping("/prescription-file")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<Map<String, String>>> prescriptionFile(
            @RequestParam Long storeId, @RequestParam("file") MultipartFile file) {
        security.validateStoreAccess(storeId);
        try {
            return APIResponse.success(Map.of("url", prescriptions.store(storeId, file)), "Prescription uploaded");
        } catch (IllegalArgumentException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.BAD_REQUEST);
        } catch (IOException e) {
            return APIResponse.error("Prescription upload failed", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private OrderDTO summary(Order order) {
        return withBilling(order, OrderDTOMapper.toDTO(order));
    }

    private OrderDTO withBilling(Order order, OrderDTO dto) {
        var billing = order.getBillingCustomer() == null
                ? BillingCustomer.legacy(order.getCustomerId()) : order.getBillingCustomer();
        boolean canReadCustomer = security.hasPermission("customer.read");
        dto.setBillingCustomer(billing.visibleTo(canReadCustomer));
        if (dto.getDeliveryInfo() != null && !canReadCustomer) {
            dto.getDeliveryInfo().setAddress(null);
        }
        if (dto.getPaymentInfo() != null && security.hasPermission("payment.read")) {
            dto.getPaymentInfo().setCashReceivedMinor(order.getPaymentInfo().getCashReceivedMinor());
        }
        return dto;
    }

    /**
     * Returns all orders.
     * @return list of OrderDTO
     */
    @GetMapping
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<OrderDTO>>> getAllOrders() {
        List<Order> orders = orderService.getAllOrders();
        List<OrderDTO> dtos = orders.stream().map(this::summary).toList();
        return APIResponse.ok(dtos);
    }

    /**
     * Returns all orders for a specific store.
     * @param storeId store ID
     * @return list of OrderDTO
     */
    @GetMapping("/store/{storeId}")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<OrderDTO>>> getOrdersByStore(@PathVariable Long storeId) {
        List<Order> orders = orderService.getOrdersByStoreId(storeId);
        List<OrderDTO> dtos = orders.stream().map(this::summary).toList();
        return APIResponse.success(dtos, "Orders retrieved successfully");
    }

    /**
     * Returns all orders for a specific customer.
     * @param customerId customer ID
     * @return list of OrderDTO
     */
    @GetMapping("/customer/{customerId}")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<OrderDTO>>> getOrdersByCustomer(@PathVariable Long customerId) {
        List<Order> orders = orderService.getOrdersByCustomerId(customerId);
        List<OrderDTO> dtos = orders.stream().map(this::summary).toList();
        return APIResponse.success(dtos, "Orders retrieved successfully");
    }

    /**
     * Returns an order by its ID.
     * @param id order ID
     * @return OrderDTO or null if not found
     */
    @GetMapping("/{id}")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<OrderDTO>> getOrder(@PathVariable Long id) {
        Order order = orderService.getOrder(id);
        if (order != null) {
            return APIResponse.success(withBilling(order, OrderDTOMapper.toDTO(order, storeService, security.hasPermission("store.read"))), "Order successfully retrieved");
        }
        return APIResponse.success(null, "Order not found");
    }

    /**
     * Places a new order. Fully maps items, delivery info, and payment info from the DTO.
     */
    @PostMapping("/new")
    @RequirePermission("order.create")
    public ResponseEntity<APIResponse<OrderDTO>> placeOrder(@Valid @RequestBody OrderDTO dto) {
        Order order = OrderDTOMapper.fromDTO(dto);
        order.setOrderDate(LocalDateTime.now());
        order.setStatus("ORDER_PLACED");
        security.validateStoreAccess(order.getStoreId());
        capabilities.require(order.getStoreId(), Capability.POS);
        if (order.getPaymentInfo() != null && "CREDIT".equalsIgnoreCase(order.getPaymentInfo().getPaymentMethod())) {
            capabilities.require(order.getStoreId(), Capability.CREDIT);
        }
        if (order.getItems() != null) {
            var types = order.getItems().stream().map(item -> item.getItemType()).collect(java.util.stream.Collectors.toSet());
            if (types.contains(4L)) capabilities.require(order.getStoreId(), Capability.PACKAGES);
            if (types.contains(5L)) capabilities.require(order.getStoreId(), Capability.SUBSCRIPTIONS);
        }
        Order saved = orderService.placeOrder(order);
        return APIResponse.success(summary(saved), "Order placed successfully");
    }

    @PostMapping("/{id}/pickup-cash-refund")
    @RequirePermission("order.refund")
    public ResponseEntity<APIResponse<Void>> refundPickup(@PathVariable Long id) {
        orderService.refundPickup(id);
        return APIResponse.success(null, "Cash refund recorded and pickup cancelled");
    }

    @PostMapping("/{id}/delivery-cash-refund")
    @RequirePermission("order.refund")
    public ResponseEntity<APIResponse<Void>> refundDelivery(@PathVariable Long id) {
        orderService.refundDelivery(id);
        return APIResponse.success(null, "Cash refund recorded and delivery cancelled");
    }

    @PostMapping("/{id}/cash-receipt")
    @RequirePermission("payment.create")
    public ResponseEntity<APIResponse<OrderDTO>> recordCashReceipt(
            @PathVariable Long id, @Valid @RequestBody CashReceiptRequest request) {
        Order order = orderService.recordCashReceipt(id, request.amountReceivedMinor());
        return APIResponse.success(summary(order), "Cash receipt recorded");
    }

    @PostMapping("/{id}/credit-receipt")
    @RequirePermission("payment.create")
    public ResponseEntity<APIResponse<OrderDTO>> recordCreditReceipt(@PathVariable Long id) {
        Order order = orderService.recordCreditReceipt(id);
        return APIResponse.success(summary(order), "Credit receipt recorded");
    }

    /**
     * Updates an existing order. Fully maps all fields from the DTO.
     */
    @PutMapping("/update/{id}")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<OrderDTO>> updateOrder(@PathVariable Long id, @Valid @RequestBody OrderDTO dto) {
        Order updatedOrder = OrderDTOMapper.fromDTO(dto);
        Order saved = orderService.updateOrder(id, updatedOrder);
        if (saved != null) {
            return APIResponse.success(summary(saved), "Order updated successfully");
        }
        return APIResponse.success(null, "Order not found");
    }

    /**
     * Cancels an order by its ID.
     * @param id order ID
     */
    @PostMapping("/{id}/cancel")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<Void>> cancelOrder(@PathVariable Long id) {
        orderService.cancelOrder(id);
        return APIResponse.success(null, "Order cancelled successfully");
    }

    /**
     * Marks an order as completed by its ID.
     * @param id order ID
     */
    @PostMapping("/{id}/complete")
    public ResponseEntity<APIResponse<Void>> completeOrder(@PathVariable Long id) {
        orderService.completeOrder(id);
        return APIResponse.success(null, "Order completed successfully");
    }

    @PutMapping("/{id}/delivery")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<OrderDTO>> saveDelivery(@PathVariable Long id,
            @RequestBody biz.craftline.server.feature.ordermanagement.api.dto.DeliveryInfoDTO dto) {
        if (!security.hasPermission("customer.read")) {
            throw new org.springframework.security.access.AccessDeniedException("Customer access required");
        }
        Order saved = orderService.saveDelivery(id, OrderDTOMapper.fromDeliveryInfoDTO(dto));
        return APIResponse.success(summary(saved), "Delivery details saved");
    }

    public record DeliveryStep(String status, String courierService, String trackingNumber) {}

    @PostMapping("/{id}/delivery/status")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<OrderDTO>> advanceDelivery(@PathVariable Long id, @RequestBody DeliveryStep step) {
        Order saved = orderService.advanceDelivery(id, step.status(), step.courierService(), step.trackingNumber());
        return APIResponse.success(summary(saved), "Delivery updated to " + saved.getStatus());
    }

    /**
     * Updates the status of an order.
     * @param id order ID
     * @param status new status
     */
    @PostMapping("/{id}/status")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<OrderDTO>> updateOrderStatus(
            @PathVariable Long id, @RequestParam String status) {
        try {
            Order saved = orderService.updateOrderStatus(id, status);
            if (saved == null) {
                return APIResponse.success(null, "Order not found");
            }
            return APIResponse.success(summary(saved), "Order status updated to " + saved.getStatus());
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        } catch (IllegalStateException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }
}
