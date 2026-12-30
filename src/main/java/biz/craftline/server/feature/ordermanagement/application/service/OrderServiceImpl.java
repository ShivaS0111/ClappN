package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.ordermanagement.domain.model.BillingCustomer;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageItemEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionApplyResult;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionOrderContext;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.feature.customermanagement.domain.service.CustomerService;
import biz.craftline.server.feature.inventorymanagement.application.enums.TransactionType;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.ordermanagement.api.dto.DiscountMismatchDetails;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderItemStatus;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderStatus;
import biz.craftline.server.feature.paymentmanagement.application.PaymentStatuses;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.domain.model.DeliveryInfo;
import biz.craftline.server.feature.ordermanagement.infra.mapper.OrderEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.mapper.OrderItemEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentInfoEntity;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class OrderServiceImpl implements OrderService {
    private final OrderRepository repository;
    private final OrderItemRepository orderItemRepository;
    private final OrderAllocationServiceImpl allocationService;
    private final OrderAllocatedLotRepository allocatedLotRepository;
    private final ProductLotService productLotService;
    private final SecurityContextService securityContextService;
    private final OrderCatalogPriceResolver orderCatalogPriceResolver;
    private final biz.craftline.server.feature.businessstore.application.service.PackagePricingService packagePricingService;
    private final PromotionService promotionService;
    private final StoreRepository storeRepository;
    private final BusinessActionAuthorization businessAuthorization;
    private final CustomerService customerService;
    private final biz.craftline.server.feature.gstcompliance.application.GstComplianceService gstComplianceService;
    private final DeliveryRules deliveryRules;
    private final OrderPrescription prescriptions;
    private final biz.craftline.server.feature.customermanagement.application.service.CustomerCreditService customerCredit;

    /**
     * Global fallback when place-order / store / business do not configure the flag.
     */
    @Value("${app.orders.accept-lower-client-discount-default:true}")
    private boolean acceptLowerClientDiscountDefault;

    @Override
    public List<Order> getAllOrders() {
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            // SYSTEM_ADMIN — unrestricted
            return repository.findAll().stream()
                    .map(OrderEntityMapper::toModel)
                    .collect(Collectors.toList());
        }
        if (accessibleStoreIds.isEmpty()) {
            return List.of();
        }
        return repository.findByStoreIdIn(accessibleStoreIds).stream()
                .map(OrderEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public List<Order> getOrdersByStoreId(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return repository.findByStoreId(storeId).stream()
                .map(OrderEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public List<Order> getOrdersByCustomerId(Long customerId) {
        List<Order> orders = repository.findByCustomerId(customerId).stream()
                .map(OrderEntityMapper::toModel)
                .collect(Collectors.toList());
        // Filter by accessible stores
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            return orders; // SYSTEM_ADMIN
        }
        return orders.stream()
                .filter(o -> o.getStoreId() != null && accessibleStoreIds.contains(o.getStoreId()))
                .collect(Collectors.toList());
    }

    @Override
    public Order getOrder(Long id) {
        Order order = repository.findById(id)
                .map(OrderEntityMapper::toModel)
                .orElse(null);
        if (order != null) {
            securityContextService.validateStoreAccess(order.getStoreId());
        }
        return order;
    }

    @Override
    public boolean isStoreActive(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return storeRepository.existsByIdAndStatus(storeId, 1);
    }

    private String currencyFor(Long storeId) {
        return StoreCurrency.code(storeId == null ? null :
                storeRepository.findById(storeId).map(StoreEntity::getCountryCode).orElse(null));
    }

    private void requireActiveStore(Long storeId) {
        if (storeId != null && !Integer.valueOf(1).equals(storeRepository.lockSalesStatus(storeId))) {
            throw new IllegalStateException("Store is inactive. Select an active store to process sales.");
        }
    }

    @Transactional
    public Order placeOrder1(Order order) {
        securityContextService.validateStoreAccess(order.getStoreId());
        requireActiveStore(order.getStoreId());
        OrderEntity entity = OrderEntityMapper.toEntity(order);
        entity.setCurrencyCode(currencyFor(order.getStoreId()));
        entity.setId(null);
        entity.setPaymentInfo(pendingTender(order));
        OrderEntity saved = repository.save(entity);
        return OrderEntityMapper.toModel(saved);
    }

    @Transactional
    public Order placeOrder(Order request) {
        securityContextService.validateStoreAccess(request.getStoreId());
        return checkout(request, null, allocationService::allocate);
    }

    @Override
    @Transactional
    public Order placeBookingOrder(Order request, java.util.Map<Long, BigDecimal> servicePrices) {
        securityContextService.validateStoreAccess(request.getStoreId());
        return checkout(request, null, allocationService::allocate, false, servicePrices);
    }

    @FunctionalInterface
    interface Reservation {
        void reserve(Long storeId, Long productId, int quantity, Long orderItemId);
    }

    // Staff checkout validates workspace access above. Customer pickup and delivery construct
    // their own request and billing identity from an authenticated customer.
    Order checkout(Order request, BillingCustomer pickup, Reservation reservation) {
        return checkout(request, pickup, reservation, false);
    }

    Order checkout(Order request, BillingCustomer customerOrder, Reservation reservation, boolean delivery) {
        return checkout(request, customerOrder, reservation, delivery, java.util.Map.of());
    }

    private Order checkout(Order request, BillingCustomer customerOrder, Reservation reservation, boolean delivery,
                           java.util.Map<Long, BigDecimal> bookingPrices) {
        requireActiveStore(request.getStoreId());
        prescriptions.apply(request);
        // basic validation
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("Order must have items");
        }
        PaymentInfoEntity tender = pendingTender(request);
        if (tender != null && request.getStoreId() == null) {
            throw new IllegalArgumentException("Cash, credit and gateway orders require a store");
        }
        if (tender != null && tender.isCredit()) {
            customerCredit.requireSale(request.getStoreId(), request.getCustomerId());
        }
        BillingCustomer billing = customerOrder != null ? customerOrder : BillingCustomer.legacy(request.getCustomerId());
        if (customerOrder == null && tender != null && request.getCustomerId() != null) {
            if (!securityContextService.hasPermission("customer.read")) {
                throw new AccessDeniedException("Customer access required");
            }
            var customer = customerService.findById(request.getCustomerId())
                    .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
            boolean inStore = customer.getStoreId() != null
                    ? Objects.equals(customer.getStoreId(), request.getStoreId())
                    : customer.getBusinessId() != null && Objects.equals(customer.getBusinessId(), requireOrderBusiness(request.getStoreId()));
            if (!inStore) {
                throw new AccessDeniedException("Customer is outside the checkout store");
            }
            billing = BillingCustomer.capture(customer);
            if (customer.getStatus() != 1 && customer.getStatus() != 2) {
                throw new IllegalArgumentException("Select an active customer or continue as guest");
            }
        }

        if (delivery && (customerOrder == null || request.getDeliveryInfo() == null)) {
            throw new IllegalArgumentException("Home delivery needs an address");
        }
        if (request.getDeliveryInfo() != null) {
            if ((customerOrder != null && !delivery) || tender == null) {
                throw new IllegalArgumentException("Home delivery needs a staff checkout order");
            }
            request.setDeliveryInfo(DeliveryWorkflow.prepare(request.getDeliveryInfo(), billing,
                    request.getItems().stream().map(item -> item.getItemType()).toList()));
        }

        var manualLineClaims = request.getItems().stream()
                .map(item -> new ManualCheckoutDiscounts.Claim(item.getManualDiscountType(), item.getManualDiscountValue()))
                .toList();
        var manualBillClaim = new ManualCheckoutDiscounts.Claim(request.getManualBillDiscountType(),
                request.getManualBillDiscountValue());
        boolean hasManual = ManualCheckoutDiscounts.supplied(manualLineClaims, manualBillClaim);
        if (hasManual) {
            Long targetBusinessId = requireOrderBusiness(request.getStoreId());
            businessAuthorization.require(targetBusinessId, "order.create");
            businessAuthorization.require(targetBusinessId, ManualCheckoutDiscounts.PERMISSION);
        }
        // Capture client-claimed discounts for verification (FE may show/apply for display).
        // Never trust these blindly — recompute and reject mismatches below.
        Double clientBillDiscount = request.getBillDiscount();
        Double clientSubtotal = request.getSubtotal();
        Double clientTotalDiscount = request.getTotalDiscount();
        Double clientTotalAmount = request.getTotalAmount();
        List<Double> clientLineDiscounts = new ArrayList<>();
        for (var it : request.getItems()) {
            clientLineDiscounts.add(it.getDiscountAmount());
        }

        // Resolve server prices first (client unit price ignored)
        List<PromotionOrderContext.Line> promoLines = new ArrayList<>();
        for (var it : request.getItems()) {
            if (it.getItemIId() == null) {
                throw new IllegalArgumentException("itemId is required on each order line");
            }
            if (it.getQuantity() <= 0) {
                throw new IllegalArgumentException("quantity must be positive for itemId=" + it.getItemIId());
            }
            BigDecimal bookingPrice = Long.valueOf(3L).equals(it.getItemType()) ? bookingPrices.get(it.getItemIId()) : null;
            double unitPrice = bookingPrice != null ? bookingPrice.doubleValue()
                    : orderCatalogPriceResolver.resolveUnitPrice(request.getStoreId(), it)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "No sell price configured for itemType=" + it.getItemType()
                                    + " itemId=" + it.getItemIId()
                                    + " at store=" + request.getStoreId()
                                    + ". Set the store offering selling price."));
            it.setPrice(unitPrice);
            promoLines.add(PromotionOrderContext.Line.builder()
                    .itemType(it.getItemType())
                    .itemId(it.getItemIId())
                    .quantity(it.getQuantity())
                    .unitPrice(BigDecimal.valueOf(unitPrice))
                    .discountAmount(BigDecimal.ZERO)
                    .build());
        }

        Long userId = null;
        try {
            userId = securityContextService.getCurrentUserId();
        } catch (Exception ignored) {
            // place-order may still proceed without user-targeted promos
        }
        // couponCode from client is an input claim; eligibility + amounts are recomputed server-side
        PromotionOrderContext promoCtx = PromotionOrderContext.builder()
                .storeId(request.getStoreId())
                .userId(userId)
                .customerId(customerOrder != null || (tender != null && request.getCustomerId() != null
                        && securityContextService.isStaff()) ? request.getCustomerId() : null)
                .couponCode(request.getCouponCode())
                .lines(promoLines)
                .build();
        PromotionApplyResult promoResult = promotionService.evaluateForOrder(promoCtx);

        boolean acceptLower = resolveAcceptLowerClientDiscount(
                request.getAcceptLowerClientDiscount(), request.getStoreId());
        boolean hasGstMode = request.getItems().stream().anyMatch(item -> item.getGstMode() != null);
        Double discountClaimPayable = hasGstMode ? null : clientTotalAmount;

        ManualCheckoutDiscounts.Result manual = null;
        ResolvedDiscounts resolved;
        if (hasManual) {
            var gross = promoLines.stream()
                    .map(line -> line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity()))).toList();
            manual = ManualCheckoutDiscounts.calculate(gross, promoResult, manualLineClaims, manualBillClaim);
            resolved = new ResolvedDiscounts(manual.subtotal(), manual.billDiscount(),
                    manual.manualBill().signum() > 0 ? manualBillClaim.snapshotType() : promoResult.getBillDiscountType(),
                    manual.totalDiscount(), promoResult.getCouponCode(), manual.payable(), manual.lineDiscounts());
            if (clientSubtotal != null && !moneyEquals(BigDecimal.valueOf(clientSubtotal), manual.subtotal(), new BigDecimal("0.02"))) {
                throw new IllegalStateException("Catalog prices changed. Refresh the preview before placing the order.");
            }
        } else {
            resolved = resolveDiscountClaims(
                    request.getDiscountResolution(),
                    acceptLower,
                    clientSubtotal, clientBillDiscount, clientTotalDiscount, discountClaimPayable,
                    clientLineDiscounts, promoResult);
        }

        for (int i = 0; i < request.getItems().size(); i++) {
            BigDecimal lineDisc = i < resolved.lineDiscounts.size()
                    ? resolved.lineDiscounts.get(i) : BigDecimal.ZERO;
            request.getItems().get(i).setDiscountAmount(lineDisc.doubleValue());
            if (lineDisc.compareTo(BigDecimal.ZERO) > 0) {
                request.getItems().get(i).setDiscountType(manual != null && manual.manualLines().get(i).signum() > 0
                        ? manualLineClaims.get(i).snapshotType() : "PROMOTION");
            } else {
                request.getItems().get(i).setDiscountType(null);
            }
        }
        request.setSubtotal(resolved.subtotal.doubleValue());
        request.setBillDiscount(resolved.billDiscount.doubleValue());
        request.setBillDiscountType(resolved.billDiscountType);
        request.setTotalDiscount(resolved.totalDiscount.doubleValue());
        request.setCouponCode(resolved.couponCode);
        gstComplianceService.normalizeOrderItems(request.getStoreId(), request.getItems());
        var gstLines = request.getItems().stream().map(item -> new CheckoutGst.Line(
                BigDecimal.valueOf(item.getPrice()).multiply(BigDecimal.valueOf(item.getQuantity())),
                item.getGstPercentage(), item.getGstMode(), item.getCgstPercentage(), item.getSgstPercentage())).toList();
        var gst = manual == null
                ? CheckoutGst.calculate(gstLines, resolved.lineDiscounts, resolved.billDiscount)
                : ManualCheckoutDiscounts.calculateGst(gstLines, manual);
        for (int i = 0; i < request.getItems().size(); i++) {
            var line = request.getItems().get(i);
            line.setGstAmount(gst.lineAmounts().get(i).doubleValue());
            if (line.getGstMode() == null || "NONE".equals(line.getGstMode())) {
                line.setGstPercentage(0.0);
                line.setSgstPercentage(null);
                line.setCgstPercentage(null);
            } else if (line.getCgstPercentage() != null && line.getSgstPercentage() != null) {
                line.setGstPercentage(line.getCgstPercentage() + line.getSgstPercentage());
            }
        }
        request.setTotalGst(gst.total().doubleValue());
        BigDecimal payable = resolved.payable.add(gst.extra());
        if (tender != null && (tender.isCash() || tender.isCredit())) payable = payable.setScale(2, RoundingMode.HALF_UP);
        BigDecimal deliveryFee = BigDecimal.ZERO.setScale(2);
        if (request.getDeliveryInfo() != null) {
            deliveryFee = deliveryRules.charge(request.getStoreId(), request.getDeliveryInfo().getAddress());
            payable = payable.add(deliveryFee);
        }
        if ((hasGstMode || hasManual) && clientTotalAmount != null && (hasManual || request.getDiscountResolution() == null)
                && !moneyEquals(BigDecimal.valueOf(clientTotalAmount), payable, new BigDecimal("0.02"))) {
            throw new IllegalStateException("Checkout total changed. Refresh the preview before placing the order.");
        }
        request.setDeliveryFee(deliveryFee.doubleValue());
        request.setTotalAmount(payable.doubleValue());
        var settlement = gstComplianceService.settle(request.getStoreId(), request.getItems(), gst,
                manual == null ? resolved.lineDiscounts : manual.gstDiscounts(), payable);

        // persist order entity (without items first to avoid cascade issues)
        var entity = OrderEntityMapper.toEntity(request);
        entity.setCustomerPickup(customerOrder != null && !delivery);
        entity.setCustomerDelivery(customerOrder != null && delivery);
        entity.setDeliveryFee(deliveryFee);
        entity.setCurrencyCode(currencyFor(request.getStoreId()));
        gstComplianceService.applySettlement(entity, settlement);
        entity.setBillingCustomer(billing);
        entity.setId(null);
        entity.setPaymentInfo(tender);
        entity.setItems(null); // detach items — we save them manually below
        entity.setStatus(OrderStatus.ORDER_PLACED.toString());
        if (entity.getOrderDate() == null) {
            entity.setOrderDate(LocalDateTime.now());
        }
        if (entity.getTotalAmount() == null) {
            entity.setTotalAmount(BigDecimal.ZERO);
        }
        entity.setSubtotal(resolved.subtotal);
        entity.setBillDiscount(resolved.billDiscount);
        entity.setBillDiscountType(resolved.billDiscountType);
        entity.setTotalDiscount(resolved.totalDiscount);
        entity.setCouponCode(resolved.couponCode);
        entity.setTotalAmount(payable);
        var saved = repository.save(entity);

        for (int i = 0; i < request.getItems().size(); i++) {
            var it = request.getItems().get(i);
            var itemEnt = OrderItemEntityMapper.toEntity(it);
            itemEnt.setId(null);
            itemEnt.setOrder(saved);
            itemEnt.setPrice(it.getPrice());
            itemEnt.setDiscountAmount(it.getDiscountAmount());
            itemEnt.setBillDiscountShare(manual == null ? gst.billShares().get(i)
                    : manual.gstDiscounts().get(i).subtract(manual.lineDiscounts().get(i)));
            itemEnt.setDiscountType(it.getDiscountType());
            itemEnt.setHsnSac(it.getHsnSac());
            itemEnt.setTaxClassification(it.getTaxClassification());
            itemEnt.setGstMode(it.getGstMode());
            itemEnt.setGstPercentage(it.getGstPercentage());
            itemEnt.setCgstPercentage(it.getCgstPercentage());
            itemEnt.setSgstPercentage(it.getSgstPercentage());
            if (itemEnt.getStatus() == null) {
                itemEnt.setStatus(OrderItemStatus.PENDING);
            }
            itemEnt.setPackageContents(null);
            if (it.getItemType() != null && it.getItemType() == 4) {
                var pkg = orderCatalogPriceResolver.findSellablePackage(request.getStoreId(), it.getItemIId())
                        .orElseThrow(() -> new IllegalArgumentException("Package is not available at this store"));
                if (itemEnt.getItemName() == null || itemEnt.getItemName().isBlank()) {
                    itemEnt.setItemName(pkg.getName());
                }
                itemEnt.setPackageContents(PackageContentsJson.write(packagePricingService.snapshotContents(pkg)));
            }
            if (it.getItemType() != null && it.getItemType() == 5) {
                itemEnt.setTermMonths(it.getTermMonths());
            }
            var savedItem = orderItemRepository.save(itemEnt);

            // Allocate inventory for physical products (itemType 1 = PRODUCT)
            if (it.getItemType() != null && it.getItemType() == 1) {
                Long offeringId = orderCatalogPriceResolver.resolveProductOfferingId(request.getStoreId(), it.getItemIId())
                        .orElseThrow(() -> new IllegalArgumentException("Product is not offered by this store"));
                reservation.reserve(request.getStoreId(), offeringId, it.getQuantity(), savedItem.getId());
            }
            if (it.getItemType() != null && it.getItemType() == 4) {
                var pkg = orderCatalogPriceResolver.findSellablePackage(request.getStoreId(), it.getItemIId())
                        .orElseThrow(() -> new IllegalArgumentException("Package is not available at this store"));
                if (pkg.getItems() != null) {
                    for (StoreOfferedPackageItemEntity component : pkg.getItems()) {
                        if (!"PRODUCT".equals(component.getItemType())) {
                            continue;
                        }
                        int componentQty = Math.max(1, component.getQuantity()) * it.getQuantity();
                        Long offeringId = orderCatalogPriceResolver.resolveProductOfferingId(request.getStoreId(), component.getItemId())
                                .orElseThrow(() -> new IllegalArgumentException("Package product is not offered by this store"));
                        allocationService.allocate(request.getStoreId(), offeringId, componentQty, savedItem.getId());
                    }
                }
            }
        }

        saved.setStatus(LifecycleStatuses.placedReserved(saved.isCustomerPickup(), saved.isCustomerDelivery()));
        repository.save(saved);

        BigDecimal redeemable = hasManual ? nz(promoResult.getTotalDiscount()) : resolved.totalDiscount;
        if (redeemable.signum() > 0) {
            promotionService.redeem(
                    hasManual ? promoResult.attributeDiscounts(promoResult.getLineDiscounts(), promoResult.getBillDiscount())
                            : promoResult.attributeDiscounts(resolved.lineDiscounts, resolved.billDiscount),
                    saved.getId(),
                    userId,
                    request.getStoreId());
        }

        return OrderEntityMapper.toDomain(saved, orderItemRepository.findByOrder_Id(saved.getId()));
    }

    private PaymentInfoEntity pendingTender(Order order) {
        if (order.getPaymentInfo() == null || order.getPaymentInfo().getPaymentMethod() == null
                || order.getPaymentInfo().getPaymentMethod().isBlank()) {
            return null;
        }
        PaymentInfoEntity tender = new PaymentInfoEntity();
        String method = order.getPaymentInfo().getPaymentMethod().trim().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("CASH", "CREDIT", "ONLINE", "CARD", "RAZORPAY", "STRIPE").contains(method)) {
            throw new IllegalArgumentException("Payment method must be cash, credit or a supported gateway");
        }
        tender.setPaymentMethod(method);
        tender.setStatus(PaymentStatuses.PENDING);
        return tender;
    }

    @Override
    @Transactional
    public Order recordCashReceipt(Long id, long amountReceivedMinor) {
        return recordCash(id, amountReceivedMinor, "payment.create");
    }

    @Override
    @Transactional
    public Order recordBookingCashReceipt(Long id, long amountReceivedMinor) {
        return recordCash(id, amountReceivedMinor, "booking.create", "booking.update", "payment.create");
    }

    private Order recordCash(Long id, long amountReceivedMinor, String... permissions) {
        if (amountReceivedMinor < 0) {
            throw new IllegalArgumentException("Cash received cannot be negative");
        }
        OrderEntity order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + id));
        Long storeId = order.getStoreId();
        if (storeId == null) {
            throw new IllegalStateException("Cash receipts require an order with a store");
        }
        securityContextService.validateStoreAccess(storeId);
        requireActiveStore(storeId);
        businessAuthorization.requireAny(requireOrderBusiness(storeId), permissions);

        PaymentInfoEntity tender = order.getPaymentInfo();
        if (tender == null || !tender.isCash() || LifecycleStatuses.sameOrder(order.getStatus(), OrderStatus.CANCELLED.name(), order.isCustomerPickup())) {
            throw new IllegalStateException("This order cannot accept a cash receipt");
        }
        BigDecimal savedTotal = order.getTotalAmount();
        if (savedTotal == null || savedTotal.signum() < 0) {
            throw new IllegalStateException("Order has no valid payable total");
        }
        BigDecimal total = savedTotal.setScale(2, RoundingMode.HALF_UP);
        if (BigDecimal.valueOf(amountReceivedMinor, 2).compareTo(total) < 0) {
            throw new IllegalArgumentException("Cash received is less than the saved order total");
        }
        String paymentStatus = tender.getStatus();
        if (tender.isPaidInFull(total)) {
            return OrderEntityMapper.toModel(order);
        }
        if (paymentStatus != null && !paymentStatus.isBlank() && !PaymentStatuses.isPending(paymentStatus)) {
            throw new IllegalStateException("Cash receipt cannot be recorded in payment status: " + paymentStatus);
        }
        if (!LifecycleStatuses.acceptsCash(order.getStatus(), order.isCustomerPickup())
                && !DeliveryWorkflow.acceptsCash(order)) {
            throw new IllegalStateException("Cash receipt cannot be recorded in order status: " + order.getStatus());
        }
        tender.setAmount(total.doubleValue());
        tender.setCashReceivedMinor(amountReceivedMinor);
        tender.setStatus(PaymentStatuses.COMPLETED);
        return OrderEntityMapper.toModel(order);
    }

    @Override
    @Transactional
    public Order recordCreditReceipt(Long id) {
        OrderEntity order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + id));
        Long storeId = order.getStoreId();
        if (storeId == null) {
            throw new IllegalStateException("Credit receipts require an order with a store");
        }
        securityContextService.validateStoreAccess(storeId);
        requireActiveStore(storeId);
        businessAuthorization.requireAny(requireOrderBusiness(storeId), "payment.create");
        PaymentInfoEntity tender = order.getPaymentInfo();
        if (tender == null || !tender.isCredit()
                || LifecycleStatuses.sameOrder(order.getStatus(), OrderStatus.CANCELLED.name(), order.isCustomerPickup())) {
            throw new IllegalStateException("This order cannot accept a credit receipt");
        }
        BigDecimal savedTotal = order.getTotalAmount();
        if (savedTotal == null || savedTotal.signum() < 0) {
            throw new IllegalStateException("Order has no valid payable total");
        }
        BigDecimal total = savedTotal.setScale(2, RoundingMode.HALF_UP);
        if (tender.isPaidInFull(total)) {
            return OrderEntityMapper.toModel(order);
        }
        String paymentStatus = tender.getStatus();
        if (paymentStatus != null && !paymentStatus.isBlank() && !PaymentStatuses.isPending(paymentStatus)) {
            throw new IllegalStateException("Credit receipt cannot be recorded in payment status: " + paymentStatus);
        }
        if (!LifecycleStatuses.acceptsCash(order.getStatus(), order.isCustomerPickup())
                && !DeliveryWorkflow.acceptsCash(order)) {
            throw new IllegalStateException("Credit receipt cannot be recorded in order status: " + order.getStatus());
        }
        customerCredit.recordSale(order);
        tender.setAmount(total.doubleValue());
        tender.setStatus(PaymentStatuses.COMPLETED);
        return OrderEntityMapper.toModel(order);
    }

    @Override
    @Transactional
    public void refundBookingCash(Long id) {
        OrderEntity order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + id));
        Long store = order.getStoreId();
        securityContextService.validateStoreAccess(store);
        requireActiveStore(store);
        businessAuthorization.requireAny(requireOrderBusiness(store), "booking.update", "booking.delete", "order.refund");
        Long actor = securityContextService.getCurrentUserId();
        if (actor == null) throw new AccessDeniedException("Refund requires a signed-in staff member");
        var payment = order.getPaymentInfo();
        var total = order.getTotalAmount();
        if (order.isCustomerPickup() || order.isCustomerDelivery() || !LifecycleStatuses.acceptsCash(order.getStatus(), false)
                || order.getCashRefundedAt() != null || total == null || total.signum() <= 0
                || payment == null || !payment.isCash() || !payment.isPaidInFull(total)
                || payment.getCashReceivedMinor() == null) {
            throw new IllegalStateException("Only fully paid, unfinished cash booking orders can be refunded");
        }
        long minor = total.movePointRight(2).longValueExact();
        if (payment.getCashReceivedMinor() < minor) throw new IllegalStateException("Incomplete cash receipt");
        order.setCashRefundedMinor(minor);
        order.setCashRefundedAt(java.time.LocalDateTime.now());
        order.setCashRefundedBy(actor);
        payment.setStatus(PaymentStatuses.REFUNDED);
        finishCancellation(id, order);
    }

    @Override
    @Transactional
    public Order updateOrder(Long id, Order order) {
        OrderEntity existing = repository.findByIdForUpdate(id).orElse(null);
        if (existing == null) return null;
        securityContextService.validateStoreAccess(existing.getStoreId());
        requireActiveStore(existing.getStoreId());
        if (order.getStoreId() != null) {
            securityContextService.validateStoreAccess(order.getStoreId());
            requireActiveStore(order.getStoreId());
        }
        if (isCashOrder(existing) || isCreditOrder(existing)) {
            if (order.getStoreId() != null && !order.getStoreId().equals(existing.getStoreId())) {
                throw new IllegalArgumentException("A cash or credit order cannot be moved to another store");
            }
            if (order.getStatus() != null && !order.getStatus().equals(existing.getStatus())) {
                throw new IllegalArgumentException("Use order lifecycle actions to change cash or credit order status");
            }
            if (order.getCustomerId() != null && !Objects.equals(existing.getCustomerId(), order.getCustomerId())) {
                throw new IllegalArgumentException("A cash or credit order cannot change its billing customer");
            }
            existing.setNotes(order.getNotes());
            if (order.getDeliveryInfo() != null) {
                DeliveryWorkflow.attach(existing, order.getDeliveryInfo());
                deliveryRules.requireArea(existing.getStoreId(), existing.getDeliveryInfo().getAddress());
            }
            return OrderEntityMapper.toModel(existing);
        }
        if (LifecycleStatuses.sameOrder(order.getStatus(), OrderStatus.CANCELLED.name(), existing.isCustomerPickup())
                && !LifecycleStatuses.sameOrder(existing.getStatus(), OrderStatus.CANCELLED.name(), existing.isCustomerPickup())) {
            cancelOrder(id);
            return getOrder(id);
        }
        OrderEntity entity = OrderEntityMapper.toEntity(order);
        entity.setId(id);
        entity.setCurrencyCode(existing.getCurrencyCode());
        entity.setPaymentInfo(existing.getPaymentInfo());
        entity.setDeliveryInfo(existing.getDeliveryInfo());
        if (entity.getStoreId() == null) {
            entity.setStoreId(existing.getStoreId());
        }
        OrderEntity saved = repository.save(entity);
        return OrderEntityMapper.toModel(saved);
    }

    @Override
    @Transactional
    public void deleteOrder(Long id) {
        repository.findByIdForUpdate(id).ifPresentOrElse(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            reverseOpenCredit(entity);
            rejectPaidCashReversal(entity);
        String status = entity.getStatus() != null ? entity.getStatus() : "";
        if (LifecycleStatuses.isCancellableOrder(status, entity.isCustomerPickup()) || status.isBlank()
                || DeliveryWorkflow.cancellable(entity)) {
            cancelOrder(id);
        }
            repository.deleteById(id);
        }, () -> {
            // no-op if missing
        });
    }

    // Cancellation and completion use LifecycleStatuses so pickup and POS keep separate terminals.

    @Override
    @Transactional
    public void cancelOrder(Long id) {
        OrderEntity entity = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        reverseOpenCredit(entity);
        rejectPaidCashReversal(entity);
        String status = entity.getStatus() != null ? entity.getStatus() : "";
        if (LifecycleStatuses.isTerminalOrder(status, entity.isCustomerPickup())) {
            throw new IllegalStateException("Cannot cancel order in status: " + status);
        }
        if (!LifecycleStatuses.isCancellableOrder(status, entity.isCustomerPickup()) && !status.isBlank()
                && !DeliveryWorkflow.cancellable(entity)) {
            throw new IllegalStateException("Cannot cancel order in status: " + status);
        }
        finishCancellation(id, entity);
    }

    @Override
    @Transactional
    public void refundPickup(Long id) {
        OrderEntity order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + id));
        Long store = order.getStoreId();
        securityContextService.validateStoreAccess(store);
        requireActiveStore(store);
        businessAuthorization.require(requireOrderBusiness(store), "order.refund");
        Long actor = securityContextService.getCurrentUserId();
        if (actor == null) throw new AccessDeniedException("Refund requires a signed-in staff member");
        var payment = order.getPaymentInfo();
        var total = order.getTotalAmount();
        if (!order.isCustomerPickup() || !LifecycleStatuses.acceptsCash(order.getStatus(), true)
                || order.getCashRefundedAt() != null || total == null || total.signum() <= 0
                || payment == null || !payment.isCash() || !payment.isPaidInFull(total)
                || payment.getCashReceivedMinor() == null) {
            throw new IllegalStateException("Only fully paid, uncollected cash pickups can be refunded");
        }
        long minor = total.movePointRight(2).longValueExact();
        if (payment.getCashReceivedMinor() < minor) throw new IllegalStateException("Incomplete cash receipt");
        order.setCashRefundedMinor(minor);
        order.setCashRefundedAt(java.time.LocalDateTime.now());
        order.setCashRefundedBy(actor);
        payment.setStatus(PaymentStatuses.REFUNDED);
        finishCancellation(id, order);
    }

    @Override
    @Transactional
    public void refundDelivery(Long id) {
        OrderEntity order = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Order not found: " + id));
        Long store = order.getStoreId();
        securityContextService.validateStoreAccess(store);
        requireActiveStore(store);
        businessAuthorization.require(requireOrderBusiness(store), "order.refund");
        Long actor = securityContextService.getCurrentUserId();
        if (actor == null) throw new AccessDeniedException("Refund requires a signed-in staff member");
        var payment = order.getPaymentInfo();
        var total = order.getTotalAmount();
        if (!DeliveryWorkflow.isDelivery(order) || !DeliveryWorkflow.cancellable(order)
                || order.getCashRefundedAt() != null || total == null || total.signum() <= 0
                || payment == null || !payment.isCash() || !payment.isPaidInFull(total)
                || payment.getCashReceivedMinor() == null) {
            throw new IllegalStateException("Only fully paid cash deliveries that have not gone out can be refunded");
        }
        long minor = total.movePointRight(2).longValueExact();
        if (payment.getCashReceivedMinor() < minor) throw new IllegalStateException("Incomplete cash receipt");
        order.setCashRefundedMinor(minor);
        order.setCashRefundedAt(java.time.LocalDateTime.now());
        order.setCashRefundedBy(actor);
        payment.setStatus(PaymentStatuses.REFUNDED);
        finishCancellation(id, order);
    }

    private void finishCancellation(Long id, OrderEntity entity) {
        releaseAllocations(id, false);
        promotionService.reverseRedemptions(id);
        entity.setStatus(OrderStatus.CANCELLED.name());
        repository.save(entity);
    }

    @Override
    @Transactional
    public void completeOrder(Long id) {
        complete(id, false);
    }

    @Override
    @Transactional
    public void completeBookingOrder(Long id) {
        complete(id, true);
    }

    private void complete(Long id, boolean booking) {
        boolean canUpdate = securityContextService.hasPermission("order.update");
        boolean canBook = securityContextService.hasPermission("booking.update");
        if (!canUpdate && !securityContextService.hasPermission("order.complete") && !(booking && canBook)) {
            throw new AccessDeniedException("Order completion permission is required");
        }
        OrderEntity entity = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        requireActiveStore(entity.getStoreId());
        String status = entity.getStatus() != null ? entity.getStatus() : "";
        if (isCashOrder(entity) || isGatewayOrder(entity) || isCreditOrder(entity)) {
            if (booking) {
                businessAuthorization.requireAny(requireOrderBusiness(entity.getStoreId()),
                        "booking.update", "order.complete", "order.update");
            } else {
                businessAuthorization.requireAny(requireOrderBusiness(entity.getStoreId()), "order.complete", "order.update");
            }
            if (!entity.getPaymentInfo().isPaidInFull(entity.getTotalAmount())) {
                throw new IllegalStateException(isCashOrder(entity)
                        ? "Record the full cash payment before completing this order"
                        : isCreditOrder(entity)
                        ? "Record the credit sale before completing this order"
                        : "Confirm the gateway payment before completing this order");
            }
            if (LifecycleStatuses.isSettledSale(status, entity.isCustomerPickup())) {
                return;
            }
        } else if (!canUpdate && !(booking && canBook)) {
            throw new AccessDeniedException("Order update permission is required");
        }
        if (!LifecycleStatuses.isCompletableOrder(status, entity.isCustomerPickup()) && !status.isBlank()) {
            throw new IllegalStateException("Cannot complete order in status: " + status);
        }
        if (DeliveryWorkflow.isDelivery(entity) && !"OUT_FOR_DELIVERY".equals(LifecycleStatuses.order(status, false))) {
            throw new IllegalStateException("Send the delivery out before marking it delivered");
        }
        releaseAllocations(id, true);
        DeliveryWorkflow.delivered(entity);
        entity.setStatus(LifecycleStatuses.completedSale(entity.isCustomerPickup(),
                entity.isCustomerDelivery() || entity.getDeliveryInfo() != null));
        repository.save(entity);
    }

    @Override
    @Transactional
    public Order updateOrderStatus(Long id, String status) {
        if (status == null || status.isBlank()) {
            throw new IllegalArgumentException("status is required");
        }
        OrderEntity entity = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        requireActiveStore(entity.getStoreId());
        OrderStatus parsed = LifecycleStatuses.parseOrder(status, entity.isCustomerPickup());
        if (parsed == OrderStatus.CANCELLED) {
            cancelOrder(id);
            return getOrder(id);
        }
        if (parsed == OrderStatus.COMPLETED || parsed == OrderStatus.PICKUP_COMPLETED || parsed == OrderStatus.DELIVERED) {
            completeOrder(id);
            return getOrder(id);
        }
        String current = entity.getStatus() != null ? entity.getStatus() : "";
        if (LifecycleStatuses.isTerminalOrder(current, entity.isCustomerPickup())) {
            throw new IllegalStateException("Cannot change status from terminal state: " + current);
        }
        if (DeliveryWorkflow.isDelivery(entity)) {
            throw new IllegalStateException("Use delivery actions to change a home delivery order");
        }
        entity.setStatus(parsed.name());
        return OrderEntityMapper.toModel(repository.save(entity));
    }

    @Override
    @Transactional
    public Order saveDelivery(Long id, DeliveryInfo delivery) {
        OrderEntity entity = deliveryOrder(id);
        if (entity.getPaymentInfo() == null) {
            throw new IllegalStateException("Home delivery needs a staff checkout order");
        }
        DeliveryWorkflow.attach(entity, delivery);
        deliveryRules.requireArea(entity.getStoreId(), entity.getDeliveryInfo().getAddress());
        return OrderEntityMapper.toModel(repository.save(entity));
    }

    @Override
    @Transactional
    public Order advanceDelivery(Long id, String status, String courier, String trackingNumber) {
        OrderEntity entity = deliveryOrder(id);
        DeliveryWorkflow.advance(entity, status, courier, trackingNumber);
        return OrderEntityMapper.toModel(repository.save(entity));
    }

    private OrderEntity deliveryOrder(Long id) {
        OrderEntity entity = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        requireActiveStore(entity.getStoreId());
        businessAuthorization.require(requireOrderBusiness(entity.getStoreId()), "order.update");
        return entity;
    }

    private boolean isCashOrder(OrderEntity order) {
        return order.getPaymentInfo() != null && order.getPaymentInfo().isCash();
    }

    private boolean isCreditOrder(OrderEntity order) {
        return order.getPaymentInfo() != null && order.getPaymentInfo().isCredit();
    }

    private void reverseOpenCredit(OrderEntity order) {
        if (!isCreditOrder(order) || !PaymentStatuses.isCompleted(order.getPaymentInfo().getStatus())) {
            return;
        }
        if (LifecycleStatuses.isSettledSale(order.getStatus(), order.isCustomerPickup())) {
            throw new IllegalStateException("Cannot cancel or delete a recorded credit sale");
        }
        customerCredit.reverseSale(order);
        order.getPaymentInfo().setStatus(PaymentStatuses.REFUNDED);
    }

    private boolean isGatewayOrder(OrderEntity order) {
        if (order.getPaymentInfo() == null || order.getPaymentInfo().getPaymentMethod() == null) {
            return false;
        }
        String method = order.getPaymentInfo().getPaymentMethod().toUpperCase(java.util.Locale.ROOT);
        return java.util.Set.of("ONLINE", "CARD", "RAZORPAY", "STRIPE").contains(method);
    }

    private Long requireOrderBusiness(Long storeId) {
        if (storeId == null) {
            throw new IllegalStateException("A cash order requires a store");
        }
        return storeRepository.findById(storeId)
                .map(StoreEntity::getBusiness)
                .map(business -> business.getId())
                .orElseThrow(() -> new IllegalStateException("A cash order requires a store with an owning business"));
    }

    private void rejectPaidCashReversal(OrderEntity order) {
        if (order.getCashRefundedAt() != null) throw new IllegalStateException("Refund history must be retained");
        if ((isCashOrder(order) || isGatewayOrder(order) || isCreditOrder(order))
                && PaymentStatuses.isCompleted(order.getPaymentInfo().getStatus())) {
            throw new IllegalStateException("Cannot cancel or delete a paid order");
        }
    }

    /**
     * Priority: place-order field → store setting → business setting → global default (true).
     */
    boolean resolveAcceptLowerClientDiscount(Boolean requestFlag, Long storeId) {
        if (requestFlag != null) {
            return requestFlag;
        }
        if (storeId != null) {
            StoreEntity store = storeRepository.findById(storeId).orElse(null);
            if (store != null) {
                if (store.getAcceptLowerClientDiscount() != null) {
                    return store.getAcceptLowerClientDiscount();
                }
                if (store.getBusiness() != null && store.getBusiness().getAcceptLowerClientDiscount() != null) {
                    return store.getBusiness().getAcceptLowerClientDiscount();
                }
            }
        }
        return acceptLowerClientDiscountDefault;
    }

    /**
     * FE may apply coupons/promos for display and send claimed amounts.
     * Server recomputes entitlement. On mismatch:
     * <ul>
     *   <li>Client claimed <b>more</b> than entitled → not proceedable; must RECONFIGURE</li>
     *   <li>Client claimed <b>less</b> → proceedable; confirm APPLY_SERVER_FULL or APPLY_CLIENT_CLAIMED</li>
     * </ul>
     * Matching claims (or no claims) use server amounts.
     */
    private static ResolvedDiscounts resolveDiscountClaims(
            String discountResolution,
            boolean acceptLowerClientDiscount,
            Double clientSubtotal,
            Double clientBillDiscount,
            Double clientTotalDiscount,
            Double clientTotalAmount,
            List<Double> clientLineDiscounts,
            PromotionApplyResult server) {
        BigDecimal tol = new BigDecimal("0.02");
        boolean anyClaim = (clientBillDiscount != null && clientBillDiscount != 0.0)
                || (clientTotalDiscount != null && clientTotalDiscount != 0.0)
                || clientTotalAmount != null
                || clientSubtotal != null
                || (clientLineDiscounts != null && clientLineDiscounts.stream()
                .anyMatch(d -> d != null && d != 0.0));

        ResolvedDiscounts serverResolved = ResolvedDiscounts.fromServer(server);
        if (!anyClaim) {
            return serverResolved;
        }

        BigDecimal claimedTotalDisc = clientTotalDiscount != null
                ? BigDecimal.valueOf(clientTotalDiscount) : sumLineDiscounts(clientLineDiscounts)
                .add(clientBillDiscount != null ? BigDecimal.valueOf(clientBillDiscount) : BigDecimal.ZERO);
        BigDecimal serverTotalDisc = nz(server.getTotalDiscount());
        BigDecimal claimedPayable = clientTotalAmount != null
                ? BigDecimal.valueOf(clientTotalAmount)
                : nz(server.getSubtotal()).subtract(claimedTotalDisc).max(BigDecimal.ZERO);

        String resolution = discountResolution != null
                ? discountResolution.trim().toUpperCase(Locale.ROOT) : null;
        if (DiscountMismatchDetails.OPT_APPLY_SERVER_FULL.equals(resolution)) {
            return serverResolved;
        }
        boolean subtotalChanged = clientSubtotal != null
                && !moneyEquals(BigDecimal.valueOf(clientSubtotal), server.getSubtotal(), tol);
        boolean inconsistentPayable = clientTotalAmount != null
                && !moneyEquals(claimedPayable, nz(server.getSubtotal()).subtract(claimedTotalDisc).max(BigDecimal.ZERO), tol);
        if (subtotalChanged || inconsistentPayable) {
            DiscountMismatchDetails mismatch = buildMismatchDetails(
                    false, clientBillDiscount, clientTotalDiscount, clientTotalAmount,
                    clientLineDiscounts, claimedTotalDisc, claimedPayable, server);
            mismatch.setReasonCode("PRICE_CHANGED");
            mismatch.setReason("Catalog prices or payable amounts changed. Review the current server total before placing the order.");
            if (clientSubtotal != null) mismatch.getClient().setSubtotal(BigDecimal.valueOf(clientSubtotal));
            mismatch.setOptions(List.of(
                    DiscountMismatchDetails.ResolutionOption.builder()
                            .code(DiscountMismatchDetails.OPT_APPLY_SERVER_FULL)
                            .label("Use current server total")
                            .description("Payable: " + server.getPayable())
                            .build(),
                    DiscountMismatchDetails.ResolutionOption.builder()
                            .code(DiscountMismatchDetails.OPT_RECONFIGURE)
                            .label("Review cart")
                            .build()));
            throw new DiscountMismatchException(mismatch);
        }

        boolean amountsMatch = amountsMatchClient(clientBillDiscount, clientTotalDiscount, clientTotalAmount,
                clientLineDiscounts, server, tol);
        if (amountsMatch) {
            return serverResolved;
        }

        // Higher discount claim, or lower payable than entitled → not proceedable
        boolean clientHigherDiscount = claimedTotalDisc.subtract(serverTotalDisc).compareTo(tol) > 0;
        boolean clientLowerPayable = nz(server.getPayable()).subtract(claimedPayable).compareTo(tol) > 0;
        List<BigDecimal> acceptedLines = toBigDecimals(clientLineDiscounts, server.getLineDiscounts().size());
        BigDecimal acceptedBill = clientBillDiscount != null ? BigDecimal.valueOf(clientBillDiscount) : BigDecimal.ZERO;
        boolean componentsValid = acceptedBill.signum() >= 0 && acceptedBill.compareTo(nz(server.getBillDiscount())) <= 0;
        for (int i = 0; i < acceptedLines.size(); i++) {
            BigDecimal line = acceptedLines.get(i);
            componentsValid &= line.signum() >= 0 && line.compareTo(server.getLineDiscounts().get(i)) <= 0;
        }
        BigDecimal componentTotal = acceptedLines.stream().reduce(acceptedBill, BigDecimal::add);
        boolean proceedable = !clientHigherDiscount && !clientLowerPayable && componentsValid
                && moneyEquals(claimedTotalDisc, componentTotal, tol);

        // Optional one-shot: accept lower client claim without 409 acknowledge
        if (resolution == null && acceptLowerClientDiscount && proceedable) {
            resolution = DiscountMismatchDetails.OPT_APPLY_CLIENT_CLAIMED;
        }

        if (DiscountMismatchDetails.OPT_APPLY_CLIENT_CLAIMED.equals(resolution)) {
            if (!proceedable) {
                throw new DiscountMismatchException(buildMismatchDetails(
                        false, clientBillDiscount, clientTotalDiscount, clientTotalAmount,
                        clientLineDiscounts, claimedTotalDisc, claimedPayable, server));
            }
            return ResolvedDiscounts.fromClientClaim(
                    server, acceptedBill, acceptedLines);
        }

        throw new DiscountMismatchException(buildMismatchDetails(
                proceedable, clientBillDiscount, clientTotalDiscount, clientTotalAmount,
                clientLineDiscounts, claimedTotalDisc, claimedPayable, server));
    }

    private static DiscountMismatchDetails buildMismatchDetails(
            boolean proceedable,
            Double clientBillDiscount,
            Double clientTotalDiscount,
            Double clientTotalAmount,
            List<Double> clientLineDiscounts,
            BigDecimal claimedTotalDisc,
            BigDecimal claimedPayable,
            PromotionApplyResult server) {
        DiscountMismatchDetails.AmountSnapshot clientSnap = DiscountMismatchDetails.AmountSnapshot.builder()
                .subtotal(nz(server.getSubtotal()))
                .billDiscount(clientBillDiscount != null ? BigDecimal.valueOf(clientBillDiscount) : BigDecimal.ZERO)
                .totalDiscount(claimedTotalDisc.setScale(4, RoundingMode.HALF_UP))
                .totalAmount(claimedPayable.setScale(4, RoundingMode.HALF_UP))
                .couponCode(server.getCouponCode())
                .lineDiscounts(toBigDecimals(clientLineDiscounts, server.getLineDiscounts().size()))
                .build();
        DiscountMismatchDetails.AmountSnapshot serverSnap = DiscountMismatchDetails.AmountSnapshot.builder()
                .subtotal(nz(server.getSubtotal()))
                .billDiscount(nz(server.getBillDiscount()))
                .totalDiscount(nz(server.getTotalDiscount()))
                .totalAmount(nz(server.getPayable()))
                .couponCode(server.getCouponCode())
                .lineDiscounts(server.getLineDiscounts() != null ? server.getLineDiscounts() : List.of())
                .build();

        List<DiscountMismatchDetails.ResolutionOption> options = new ArrayList<>();
        String reasonCode;
        String reason;
        if (!proceedable) {
            reasonCode = DiscountMismatchDetails.REASON_CLIENT_HIGHER;
            reason = "Client applied a higher discount (or lower payable) than entitled. "
                    + "Reconfigure promotions/cart; cannot confirm the claimed amounts.";
            options.add(DiscountMismatchDetails.ResolutionOption.builder()
                    .code(DiscountMismatchDetails.OPT_RECONFIGURE)
                    .label("Reconfigure")
                    .description("Adjust coupon/items so claimed discount does not exceed server entitlement, then place again.")
                    .build());
        } else {
            reasonCode = DiscountMismatchDetails.REASON_CLIENT_LOWER;
            reason = "Client applied a lower discount than entitled (store discretion). "
                    + "Confirm full entitled discount or keep the lower applied amount.";
            options.add(DiscountMismatchDetails.ResolutionOption.builder()
                    .code(DiscountMismatchDetails.OPT_APPLY_SERVER_FULL)
                    .label("Apply full entitled discount")
                    .description("Use server-computed discount: totalDiscount=" + serverSnap.getTotalDiscount()
                            + ", payable=" + serverSnap.getTotalAmount())
                    .build());
            options.add(DiscountMismatchDetails.ResolutionOption.builder()
                    .code(DiscountMismatchDetails.OPT_APPLY_CLIENT_CLAIMED)
                    .label("Keep applied (lower) discount")
                    .description("Proceed with client-claimed amounts (store discretion): totalDiscount="
                            + clientSnap.getTotalDiscount() + ", payable=" + clientSnap.getTotalAmount())
                    .build());
        }

        return DiscountMismatchDetails.builder()
                .proceedable(proceedable)
                .reasonCode(reasonCode)
                .reason(reason)
                .client(clientSnap)
                .server(serverSnap)
                .options(options)
                .build();
    }

    private static boolean amountsMatchClient(
            Double clientBillDiscount,
            Double clientTotalDiscount,
            Double clientTotalAmount,
            List<Double> clientLineDiscounts,
            PromotionApplyResult server,
            BigDecimal tol) {
        if (clientBillDiscount != null
                && !moneyEquals(BigDecimal.valueOf(clientBillDiscount), server.getBillDiscount(), tol)) {
            return false;
        }
        if (clientTotalDiscount != null
                && !moneyEquals(BigDecimal.valueOf(clientTotalDiscount), server.getTotalDiscount(), tol)) {
            return false;
        }
        if (clientTotalAmount != null
                && !moneyEquals(BigDecimal.valueOf(clientTotalAmount), server.getPayable(), tol)) {
            return false;
        }
        if (clientLineDiscounts != null) {
            for (int i = 0; i < clientLineDiscounts.size(); i++) {
                Double claimed = clientLineDiscounts.get(i);
                if (claimed == null) {
                    continue;
                }
                BigDecimal serverLine = i < server.getLineDiscounts().size()
                        ? server.getLineDiscounts().get(i) : BigDecimal.ZERO;
                if (!moneyEquals(BigDecimal.valueOf(claimed), serverLine, tol)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean moneyEquals(BigDecimal a, BigDecimal b, BigDecimal tol) {
        return nz(a).subtract(nz(b)).abs().compareTo(tol) <= 0;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    private static BigDecimal sumLineDiscounts(List<Double> lines) {
        if (lines == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (Double d : lines) {
            if (d != null) {
                sum = sum.add(BigDecimal.valueOf(d));
            }
        }
        return sum;
    }

    private static List<BigDecimal> toBigDecimals(List<Double> clientLines, int size) {
        List<BigDecimal> out = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Double v = clientLines != null && i < clientLines.size() ? clientLines.get(i) : null;
            out.add(v != null ? BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP) : BigDecimal.ZERO);
        }
        return out;
    }

    private static final class ResolvedDiscounts {
        final BigDecimal subtotal;
        final BigDecimal billDiscount;
        final String billDiscountType;
        final BigDecimal totalDiscount;
        final String couponCode;
        final BigDecimal payable;
        final List<BigDecimal> lineDiscounts;

        private ResolvedDiscounts(BigDecimal subtotal, BigDecimal billDiscount, String billDiscountType,
                                  BigDecimal totalDiscount, String couponCode, BigDecimal payable,
                                  List<BigDecimal> lineDiscounts) {
            this.subtotal = subtotal;
            this.billDiscount = billDiscount;
            this.billDiscountType = billDiscountType;
            this.totalDiscount = totalDiscount;
            this.couponCode = couponCode;
            this.payable = payable;
            this.lineDiscounts = lineDiscounts;
        }

        static ResolvedDiscounts fromServer(PromotionApplyResult server) {
            return new ResolvedDiscounts(
                    nz(server.getSubtotal()),
                    nz(server.getBillDiscount()),
                    server.getBillDiscountType(),
                    nz(server.getTotalDiscount()),
                    server.getCouponCode(),
                    nz(server.getPayable()),
                    server.getLineDiscounts() != null ? server.getLineDiscounts() : List.of());
        }

        static ResolvedDiscounts fromClientClaim(
                PromotionApplyResult server,
                BigDecimal acceptedBill,
                List<BigDecimal> lines) {
            BigDecimal bill = acceptedBill.setScale(4, RoundingMode.HALF_UP);
            BigDecimal totalDisc = lines.stream().reduce(bill, BigDecimal::add);
            return new ResolvedDiscounts(
                    nz(server.getSubtotal()),
                    bill,
                    server.getBillDiscountType(),
                    totalDisc.setScale(4, RoundingMode.HALF_UP),
                    server.getCouponCode(),
                    nz(server.getSubtotal()).subtract(totalDisc).max(BigDecimal.ZERO),
                    lines);
        }
    }

    private long currentActorId() {
        try {
            Long userId = securityContextService.getCurrentUserId();
            return userId != null ? userId : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    /** confirmSale=true converts blocked stock to sold; false only unblocks (cancel). */
    private void releaseAllocations(Long orderId, boolean confirmSale) {
        List<OrderItemEntity> items = orderItemRepository.findByOrder_Id(orderId);
        if (items.isEmpty()) {
            return;
        }
        List<Long> itemIds = items.stream().map(OrderItemEntity::getId).toList();
        List<OrderAllocatedLotEntity> allocations = allocatedLotRepository.findByOrderItemIdIn(itemIds);
        for (OrderAllocatedLotEntity alloc : allocations) {
            int qty = alloc.getAllocatedQuantity();
            long actorId = currentActorId();
            productLotService.recordTransaction(
                    alloc.getProductLotId(), TransactionType.UNBLOCK, qty,
                    confirmSale ? "ORDER_COMPLETE_UNBLOCK" : "ORDER_CANCEL_UNBLOCK",
                    String.valueOf(orderId), actorId);
            if (confirmSale) {
                productLotService.recordTransaction(
                        alloc.getProductLotId(), TransactionType.SOLD, qty,
                        "ORDER_COMPLETE_SOLD", String.valueOf(orderId), actorId);
            }
        }
    }
}
