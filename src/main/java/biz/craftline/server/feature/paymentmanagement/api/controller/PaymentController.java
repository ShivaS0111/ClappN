package biz.craftline.server.feature.paymentmanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.api.request.InitiatePaymentRequest;
import biz.craftline.server.feature.paymentmanagement.api.response.InitiatePaymentResponse;
import biz.craftline.server.feature.paymentmanagement.domain.service.PaymentService;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentTransaction;
import biz.craftline.server.feature.paymentmanagement.infra.repository.PaymentTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentTransactionRepository txRepo;
    private final StoreRepository storeRepository;
    private final OrderRepository orderRepository;
    private final SecurityContextService securityContextService;

    @PostMapping("/initiate")
    @RequirePermission("payment.create")
    public ResponseEntity<?> initiate(@RequestBody InitiatePaymentRequest req) {
        try {
            if (req.getOrderId() == null || req.getOrderId() <= 0) {
                return ResponseEntity.badRequest().body("Invalid orderId");
            }
        // Amounts are always minor units (cents/paise)
        if (req.getAmount() == null || req.getAmount() <= 0) {
            return ResponseEntity.badRequest().body("Invalid amount (use minor units, e.g. paise/cents)");
        }
            if (req.getCurrency() == null || req.getCurrency().trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Currency is required");
            }
            if (req.getGateway() == null || req.getGateway().trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Payment gateway is required");
            }

            // Scope: caller must access the order's store
            OrderEntity order = orderRepository.findById(req.getOrderId())
                    .orElseThrow(() -> new IllegalArgumentException("Order not found: " + req.getOrderId()));
            securityContextService.validateStoreAccess(order.getStoreId());
            if (order.getPaymentInfo() != null && order.getPaymentInfo().isCash()) {
                return ResponseEntity.badRequest().body("Cash orders use the cash receipt endpoint");
            }
            if (biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.isTerminalOrder(
                    order.getStatus(), order.isCustomerPickup())) {
                return ResponseEntity.badRequest().body("This order cannot accept a gateway payment");
            }
            if (order.getPaymentInfo() != null && order.getPaymentInfo().isPaidInFull(order.getTotalAmount())) {
                return ResponseEntity.badRequest().body("This order is already paid");
            }
            if (order.getStoreId() != null && !storeRepository.existsByIdAndStatus(order.getStoreId(), 1)) {
                return ResponseEntity.badRequest().body("Store is inactive. Payment cannot be initiated.");
            }

            String currency = order.getCurrencyCode() == null ? "INR" : order.getCurrencyCode();
            if (!currency.equalsIgnoreCase(req.getCurrency())) {
                return ResponseEntity.badRequest().body("Currency does not match the order");
            }
            req.setCurrency(currency);

            // Amount must match order total in minor units (paise/cents)
            if (order.getTotalAmount() != null) {
                long expectedMinor = order.getTotalAmount()
                        .movePointRight(2)
                        .setScale(0, java.math.RoundingMode.HALF_UP)
                        .longValueExact();
                if (!req.getAmount().equals(expectedMinor)) {
                    return ResponseEntity.badRequest().body(
                            "Amount mismatch: expected " + expectedMinor
                                    + " minor units for order total " + order.getTotalAmount());
                }
            }

            log.info("Initiating payment: orderId={}, amount={}, currency={}, gateway={}",
                    req.getOrderId(), req.getAmount(), req.getCurrency(), req.getGateway());

            InitiatePaymentResponse response = paymentService.initiate(req);
            return biz.craftline.server.util.APIResponse.success(response);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Payment initiation failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Payment initiation failed: " + e.getMessage());
        }
    }

    @GetMapping("/order/{orderId}")
    @RequirePermission("payment.read")
    public ResponseEntity<?> byOrder(@PathVariable Long orderId) {
        try {
            OrderEntity order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
            securityContextService.validateStoreAccess(order.getStoreId());
            return ResponseEntity.ok(txRepo.findByOrderId(String.valueOf(orderId)));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (Exception e) {
            log.error("Error fetching payments for order", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error fetching payments: " + e.getMessage());
        }
    }

    @GetMapping("/status/{providerPaymentId}")
    @RequirePermission("payment.read")
    public ResponseEntity<?> status(@PathVariable String providerPaymentId) {
        try {
            if (providerPaymentId == null || providerPaymentId.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("providerPaymentId is required");
            }
            Optional<PaymentTransaction> tx = txRepo.findByProviderPaymentId(providerPaymentId);
            if (tx.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body("Payment transaction not found");
            }

            PaymentTransaction payment = tx.get();
            assertCanAccessPayment(payment);
            return ResponseEntity.ok(payment);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (Exception e) {
            log.error("Error fetching payment status", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error fetching status: " + e.getMessage());
        }
    }

    @PostMapping("/razorpay/verify")
    @RequirePermission("payment.create")
    public ResponseEntity<?> verifyRazorpay(@RequestBody RazorpayVerifyRequest request) {
        try {
            OrderEntity order = gatewayOrder(request.orderId());
            PaymentTransaction settled = paymentService.settleRazorpay(
                    order.getId(), request.razorpayOrderId(), request.razorpayPaymentId(), request.razorpaySignature());
            return biz.craftline.server.util.APIResponse.success(settled, "Razorpay payment verified");
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Razorpay verification failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Razorpay verification failed: " + e.getMessage());
        }
    }

    @PostMapping("/stripe/session")
    @RequirePermission("payment.create")
    public ResponseEntity<?> verifyStripe(@RequestBody StripeSessionRequest request) {
        try {
            OrderEntity order = gatewayOrder(request.orderId());
            PaymentTransaction settled = paymentService.settleStripeSession(order.getId(), request.sessionId());
            return biz.craftline.server.util.APIResponse.success(settled, "Stripe payment verified");
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Stripe verification failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Stripe verification failed: " + e.getMessage());
        }
    }

    @PostMapping("/{providerPaymentId}/confirm")
    @RequirePermission("payment.create")
    public ResponseEntity<?> confirm(@PathVariable String providerPaymentId) {
        try {
            PaymentTransaction existing = txRepo.findByProviderPaymentId(providerPaymentId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment transaction not found"));
            assertCanAccessPayment(existing);
            PaymentTransaction confirmed = paymentService.confirm(providerPaymentId);
            return ResponseEntity.ok(confirmed);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Payment confirm failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Payment confirm failed: " + e.getMessage());
        }
    }

    @PostMapping("/{providerPaymentId}/refund")
    @RequirePermission("payment.refund")
    public ResponseEntity<?> refund(
            @PathVariable String providerPaymentId,
            @RequestBody(required = false) biz.craftline.server.feature.paymentmanagement.api.request.RefundPaymentRequest body) {
        try {
            PaymentTransaction existing = txRepo.findByProviderPaymentId(providerPaymentId)
                    .orElseThrow(() -> new IllegalArgumentException("Payment transaction not found"));
            assertCanAccessPayment(existing);
            Long amount = body != null ? body.getAmount() : null;
            PaymentTransaction refunded = paymentService.refund(providerPaymentId, amount);
            return ResponseEntity.ok(refunded);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Payment refund failed", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Payment refund failed: " + e.getMessage());
        }
    }

    private OrderEntity gatewayOrder(Long orderId) {
        if (orderId == null || orderId <= 0) {
            throw new IllegalArgumentException("Invalid orderId");
        }
        OrderEntity order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + orderId));
        securityContextService.validateStoreAccess(order.getStoreId());
        if (order.getPaymentInfo() != null && order.getPaymentInfo().isCash()) {
            throw new IllegalArgumentException("Cash orders use the cash receipt endpoint");
        }
        return order;
    }

    public record RazorpayVerifyRequest(Long orderId, String razorpayOrderId, String razorpayPaymentId, String razorpaySignature) {}

    public record StripeSessionRequest(Long orderId, String sessionId) {}

    private void assertCanAccessPayment(PaymentTransaction payment) {
        if (securityContextService.isSystemAdmin()) {
            return;
        }
        String orderIdRaw = payment.getOrderId();
        if (orderIdRaw == null || orderIdRaw.isBlank()) {
            throw new AccessDeniedException("Payment is not linked to an accessible order");
        }
        try {
            Long orderId = Long.parseLong(orderIdRaw.trim());
            OrderEntity order = orderRepository.findById(orderId)
                    .orElseThrow(() -> new AccessDeniedException("Order not found for payment"));
            securityContextService.validateStoreAccess(order.getStoreId());
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException("Invalid order reference on payment");
        }
    }
}
