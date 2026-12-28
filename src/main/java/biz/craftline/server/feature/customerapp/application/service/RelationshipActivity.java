package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.invoicemanagement.application.enums.InvoiceStatus;
import biz.craftline.server.feature.invoicemanagement.infra.entity.InvoiceEntity;
import biz.craftline.server.feature.invoicemanagement.infra.repository.InvoiceRepository;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.ordermanagement.api.mapper.BookingDetailsDTOMapper;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.application.service.BookingDetailsNameEnricher;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.BookingDetailsEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.paymentmanagement.infra.entity.PaymentTransaction;
import biz.craftline.server.feature.paymentmanagement.infra.repository.PaymentTransactionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Booking, subscription and payment details shown on a customer relationship page. */
@Service
@RequiredArgsConstructor
public class RelationshipActivity {
    private final BookingServiceRepository bookingServices;
    private final BookingDetailsNameEnricher names;
    private final CustomerSubscriptionRepository subscriptions;
    private final CustomerSubscriptionSeatRepository seats;
    private final CustomerSubscriptionEntitlementRepository entitlements;
    private final CustomerSubscriptionVisitRepository visits;
    private final StoreSubscriptionPackageRepository packages;
    private final ServicesOfferedByStoreRepository services;
    private final CustomerRepository customers;
    private final InvoiceRepository invoices;
    private final PaymentTransactionRepository transactions;

    public record Booking(Long id, Long storeId, String date, String time, String status, String location,
                          String service, String staff, Integer minutes, String address, String notes,
                          Long subscriptionId, Long orderId, Long invoiceId) {}
    public record Visit(String service, boolean unlimited, Integer quota, int remaining, int reserved) {}
    public record Subscription(Long id, Long storeId, String name, String status, LocalDate start, LocalDate end,
                               Integer termMonths, boolean buyer, Integer seatCount, List<String> members,
                               List<Visit> visits, Long orderId, Long invoiceId) {}
    public record Payment(BigDecimal amount, BigDecimal cashReceived, BigDecimal subtotal, BigDecimal tax,
                          BigDecimal refunded, LocalDateTime refundedAt, Long invoiceId, String invoiceStatus,
                          String reference, LocalDateTime paidAt) {}

    public List<Booking> bookings(List<BookingDetailsEntity> rows, List<OrderEntity> orders) {
        if (rows.isEmpty()) return List.of();
        Map<Long, Long> orderByItem = new HashMap<>();
        for (OrderEntity order : orders) {
            for (OrderItemEntity item : order.getItems()) orderByItem.put(item.getId(), order.getId());
        }
        List<BookingDetailsDTO> dtos = new ArrayList<>();
        for (BookingDetailsEntity row : rows) {
            BookingDetails model = BookingDetailsEntityMapper.toModel(row);
            List<Long> ids = bookingServices.findByBookingIdOrderById(row.getId()).stream()
                    .map(BookingServiceEntity::getStoreServiceId).toList();
            if (!ids.isEmpty()) model.setServiceIds(ids);
            dtos.add(BookingDetailsDTOMapper.toDTO(model));
        }
        return names.enrichAll(dtos).stream().map(b -> new Booking(b.getId(), b.getStoreId(), b.getAppointmentDay(),
                b.getAppointmentTime(), LifecycleStatuses.booking(b.getBookingStatus()), b.getLocationType(),
                b.getServiceName(), b.getStaffName(), b.getDurationMinutes(), b.getAddress(), b.getNotes(),
                b.getSubscriptionId(), b.getOrderItemId() == null ? null : orderByItem.get(b.getOrderItemId()),
                b.getInvoiceId()))
                .sorted(Comparator.comparing((Booking b) -> Objects.toString(b.date(), "") + " " + Objects.toString(b.time(), ""))
                        .thenComparing(Booking::id).reversed())
                .toList();
    }

    public List<Subscription> subscriptions(Map<Long, Set<Long>> storesByCustomer, Long userId) {
        Map<Long, CustomerSubscriptionEntity> found = new LinkedHashMap<>();
        for (var entry : storesByCustomer.entrySet()) {
            Stream<CustomerSubscriptionEntity> mine = Stream.concat(
                    subscriptions.findByBuyerCustomerId(entry.getKey()).stream(),
                    seats.findByCustomerId(entry.getKey()).stream().map(CustomerSubscriptionSeatEntity::getSubscription));
            mine.filter(s -> s != null && entry.getValue().contains(s.getStoreId()))
                    .forEach(s -> found.putIfAbsent(s.getId(), s));
        }
        if (userId != null) {
            Set<Long> allowed = storesByCustomer.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
            seats.findByUserId(userId).stream().map(CustomerSubscriptionSeatEntity::getSubscription)
                    .filter(s -> s != null && allowed.contains(s.getStoreId()))
                    .forEach(s -> found.putIfAbsent(s.getId(), s));
        }
        return found.values().stream().sorted(Comparator.comparing(CustomerSubscriptionEntity::getId).reversed())
                .map(s -> subscription(s, storesByCustomer)).toList();
    }

    private Subscription subscription(CustomerSubscriptionEntity s, Map<Long, Set<Long>> storesByCustomer) {
        String name = packages.findById(s.getPackageId()).map(StoreSubscriptionPackageEntity::getName)
                .orElse("Subscription #" + s.getId());
        String status = "ACTIVE".equals(s.getStatus()) && s.getEndDate() != null && s.getEndDate().isBefore(LocalDate.now())
                ? "EXPIRED" : s.getStatus();
        boolean buyer = storesByCustomer.getOrDefault(s.getBuyerCustomerId(), Set.of()).contains(s.getStoreId());
        List<String> members = seats.findBySubscription_IdOrderBySeatNumberAsc(s.getId()).stream()
                .filter(seat -> seat.getCustomerId() != null)
                .map(seat -> customers.findById(seat.getCustomerId())
                        .map(c -> Stream.of(c.getFirstName(), c.getLastName()).filter(v -> v != null && !v.isBlank())
                                .collect(Collectors.joining(" ")))
                        .filter(v -> !v.isBlank()).orElse("Customer #" + seat.getCustomerId()))
                .toList();
        List<Visit> included = entitlements.findBySubscription_Id(s.getId()).stream().map(e -> {
            String service = services.findById(e.getStoreServiceId()).map(StoreOfferedServiceEntity::getAliasName)
                    .orElse("Service #" + e.getStoreServiceId());
            int reserved = visits.findBySubscriptionIdAndStoreServiceIdAndStatus(s.getId(), e.getStoreServiceId(), "RESERVED").size();
            int remaining = Math.max(0, (e.getRemainingVisits() == null ? 0 : e.getRemainingVisits()) - reserved);
            return new Visit(service, Boolean.TRUE.equals(e.getUnlimited()), e.getVisitQuota(), remaining, reserved);
        }).toList();
        return new Subscription(s.getId(), s.getStoreId(), name, status, s.getStartDate(), s.getEndDate(),
                s.getTermMonths(), buyer, s.getSeatCount(), members, included,
                buyer ? s.getOrderId() : null, buyer ? s.getInvoiceId() : null);
    }

    public Map<Long, Payment> payments(List<OrderEntity> orders) {
        if (orders.isEmpty()) return Map.of();
        Map<Long, InvoiceEntity> invoiceByOrder = new HashMap<>();
        for (InvoiceEntity invoice : invoices.findByOrderIdInOrderByIdDesc(orders.stream().map(OrderEntity::getId).toList())) {
            boolean voided = invoice.getStatus() == InvoiceStatus.VOID || invoice.getStatus() == InvoiceStatus.CANCELLED;
            if (!voided) invoiceByOrder.putIfAbsent(invoice.getOrderId(), invoice);
        }
        List<String> online = orders.stream()
                .filter(o -> o.getPaymentInfo() != null && o.getPaymentInfo().getPaymentMethod() != null && !o.getPaymentInfo().isCash())
                .map(o -> String.valueOf(o.getId())).toList();
        Map<String, PaymentTransaction> latest = new HashMap<>();
        if (!online.isEmpty()) {
            for (PaymentTransaction t : transactions.findByOrderIdInOrderByIdDesc(online)) latest.putIfAbsent(t.getOrderId(), t);
        }
        Map<Long, Payment> result = new HashMap<>();
        for (OrderEntity order : orders) {
            var info = order.getPaymentInfo();
            InvoiceEntity invoice = invoiceByOrder.get(order.getId());
            PaymentTransaction t = latest.get(String.valueOf(order.getId()));
            result.put(order.getId(), new Payment(
                    info == null || info.getAmount() == null ? null : BigDecimal.valueOf(info.getAmount()),
                    info == null ? null : minor(info.getCashReceivedMinor()),
                    order.getSubtotal(), order.getTotalGst(),
                    minor(order.getCashRefundedMinor()), order.getCashRefundedAt(),
                    invoice == null ? null : invoice.getId(),
                    invoice == null || invoice.getStatus() == null ? null : invoice.getStatus().name(),
                    t == null ? null : t.getProviderPaymentId() != null ? t.getProviderPaymentId() : t.getProviderOrderId(),
                    t == null ? null : t.getCompletedAt()));
        }
        return result;
    }

    private static BigDecimal minor(Long value) {
        return value == null ? null : BigDecimal.valueOf(value, 2);
    }
}
