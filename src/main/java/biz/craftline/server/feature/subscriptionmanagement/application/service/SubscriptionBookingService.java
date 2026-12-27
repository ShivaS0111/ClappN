package biz.craftline.server.feature.subscriptionmanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionVisitEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionEntitlementRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionVisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SubscriptionBookingService {
    private final CustomerSubscriptionRepository subscriptionRepository;
    private final CustomerSubscriptionSeatRepository seatRepository;
    private final CustomerSubscriptionEntitlementRepository entitlementRepository;
    private final CustomerSubscriptionVisitRepository visitRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;

    public void validateNewBooking(BookingDetails booking) {
        List<Long> requested = requestedServices(booking);
        if (requested.isEmpty()) {
            throw new IllegalArgumentException("Select at least one service");
        }
        List<Long> resolved = new ArrayList<>();
        for (Long serviceId : requested) {
            resolved.add(resolveStoreServiceId(booking.getStoreId(), serviceId));
        }
        booking.setServiceIds(resolved);
        booking.setServiceId(resolved.get(0));

        if (booking.getSubscriptionSeatId() == null && booking.getSubscriptionId() == null) {
            return;
        }
        if (booking.getSubscriptionSeatId() == null) {
            throw new IllegalArgumentException("subscriptionSeatId is required for a subscription visit");
        }
        CustomerSubscriptionSeatEntity seat = seatRepository.findById(booking.getSubscriptionSeatId())
                .orElseThrow(() -> new IllegalArgumentException("Subscription seat not found"));
        CustomerSubscriptionEntity sold = seat.getSubscription();
        expireIfNeeded(sold);
        if (booking.getSubscriptionId() != null && !Objects.equals(booking.getSubscriptionId(), sold.getId())) {
            throw new IllegalArgumentException("Seat does not belong to that subscription");
        }
        booking.setSubscriptionId(sold.getId());
        if (!Objects.equals(sold.getStoreId(), booking.getStoreId())) {
            throw new IllegalArgumentException("Subscription belongs to another store");
        }
        if (!"ACTIVE".equals(sold.getStatus()) || sold.getEndDate().isBefore(LocalDate.now())
                || sold.getStartDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Subscription is not active");
        }
        if (!Objects.equals(seat.getCustomerId(), booking.getCustomerId())) {
            throw new IllegalArgumentException("Booking customer must match the subscription seat");
        }
        for (Long storeServiceId : resolved) {
            CustomerSubscriptionEntitlementEntity entitlement = entitlementRepository
                    .findBySubscription_IdAndStoreServiceId(sold.getId(), storeServiceId)
                    .orElseThrow(() -> new IllegalArgumentException("Service is not included in this subscription"));
            if (!Boolean.TRUE.equals(entitlement.getUnlimited())) {
                int reserved = visitRepository
                        .findBySubscriptionIdAndStoreServiceIdAndStatus(sold.getId(), storeServiceId, "RESERVED")
                        .size();
                int remaining = entitlement.getRemainingVisits() == null ? 0 : entitlement.getRemainingVisits();
                if (remaining - reserved < 1) {
                    throw new IllegalArgumentException("No remaining visits for this service");
                }
            }
        }
    }

    @Transactional
    public void onCreated(BookingDetails booking) {
        if (booking.getSubscriptionSeatId() == null) {
            return;
        }
        for (Long storeServiceId : requestedServices(booking)) {
            CustomerSubscriptionVisitEntity visit = new CustomerSubscriptionVisitEntity();
            visit.setSubscriptionId(booking.getSubscriptionId());
            visit.setSeatId(booking.getSubscriptionSeatId());
            visit.setBookingId(booking.getId());
            visit.setStoreServiceId(storeServiceId);
            visit.setStatus("RESERVED");
            visitRepository.save(visit);
        }
    }

    @Transactional
    public void onStatusChange(Long bookingId, String status) {
        for (CustomerSubscriptionVisitEntity visit : visitRepository.findByBookingId(bookingId)) {
            if (!"RESERVED".equals(visit.getStatus())) {
                continue;
            }
            if ("CANCELLED".equalsIgnoreCase(status)) {
                visit.setStatus("RESTORED");
                visitRepository.save(visit);
                continue;
            }
            if (biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.consumesVisit(status)) {
                CustomerSubscriptionEntitlementEntity entitlement = entitlementRepository
                        .findBySubscription_IdAndStoreServiceId(visit.getSubscriptionId(), visit.getStoreServiceId())
                        .orElse(null);
                if (entitlement != null && !Boolean.TRUE.equals(entitlement.getUnlimited())) {
                    int remaining = entitlement.getRemainingVisits() == null ? 0 : entitlement.getRemainingVisits();
                    entitlement.setRemainingVisits(Math.max(0, remaining - 1));
                    entitlementRepository.save(entitlement);
                }
                visit.setStatus("CONSUMED");
                visitRepository.save(visit);
            }
        }
    }

    @Transactional
    public void onDeleted(Long bookingId) {
        onStatusChange(bookingId, "CANCELLED");
    }

    private List<Long> requestedServices(BookingDetails booking) {
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        if (booking.getServiceIds() != null) {
            booking.getServiceIds().stream().filter(Objects::nonNull).forEach(ids::add);
        }
        if (ids.isEmpty() && booking.getServiceId() != null) {
            ids.add(booking.getServiceId());
        }
        return new ArrayList<>(ids);
    }

    private Long resolveStoreServiceId(Long storeId, Long serviceId) {
        if (serviceId == null) {
            throw new IllegalArgumentException("serviceId is required");
        }
        return servicesOfferedByStoreRepository.findById(serviceId)
                .filter(offering -> Objects.equals(offering.getStoreId(), storeId))
                .map(StoreOfferedServiceEntity::getId)
                .or(() -> servicesOfferedByStoreRepository.findByStoreIdAndBusinessServiceId(storeId, serviceId)
                        .map(StoreOfferedServiceEntity::getId))
                .orElseThrow(() -> new IllegalArgumentException("Service is not offered by this store"));
    }

    private void expireIfNeeded(CustomerSubscriptionEntity sold) {
        if ("ACTIVE".equals(sold.getStatus()) && sold.getEndDate() != null && sold.getEndDate().isBefore(LocalDate.now())) {
            sold.setStatus("EXPIRED");
            subscriptionRepository.save(sold);
        }
    }
}
