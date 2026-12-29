package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.ordermanagement.application.enums.BookingStatus;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.domain.service.BookingDetailsService;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.BookingDetailsEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.subscriptionmanagement.application.service.SubscriptionBookingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class BookingDetailsServiceImpl implements BookingDetailsService {
    private final BookingDetailsRepository repository;
    private final SecurityContextService securityContextService;
    private final SubscriptionBookingService subscriptionBookingService;
    private final BookingCompletionInvoiceService bookingCompletionInvoiceService;
    private final BookingServiceRepository bookingServiceRepository;
    private final BookingVisitService bookingVisitService;
    private final biz.craftline.server.feature.sharedops.CustomerNoticeService notices;
    private final biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability;

    @Autowired
    public BookingDetailsServiceImpl(BookingDetailsRepository repository,
                                     SecurityContextService securityContextService,
                                     SubscriptionBookingService subscriptionBookingService,
                                     BookingCompletionInvoiceService bookingCompletionInvoiceService,
                                     BookingServiceRepository bookingServiceRepository,
                                     BookingVisitService bookingVisitService,
                                     biz.craftline.server.feature.sharedops.CustomerNoticeService notices,
                                     biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability) {
        this.staffAvailability = staffAvailability;
        this.repository = repository;
        this.securityContextService = securityContextService;
        this.subscriptionBookingService = subscriptionBookingService;
        this.bookingCompletionInvoiceService = bookingCompletionInvoiceService;
        this.bookingServiceRepository = bookingServiceRepository;
        this.bookingVisitService = bookingVisitService;
        this.notices = notices;
    }

    @Override
    public boolean canAssignStaff(Long storeId, Long staffId) {
        securityContextService.validateStoreAccess(storeId);
        try {
            securityContextService.requireBookingStaff(storeId, staffId);
            return true;
        } catch (IllegalArgumentException unavailable) {
            return false;
        }
    }

    @Override
    public List<BookingDetails> getAllBookingDetails() {
        List<Long> storeIds = securityContextService.getAccessibleStoreIds();
        if (storeIds == null) {
            return withServices(repository.findAll().stream()
                    .map(BookingDetailsEntityMapper::toModel)
                    .collect(Collectors.toList()));
        }
        if (storeIds.isEmpty()) {
            return List.of();
        }
        return withServices(repository.findByStoreIdIn(storeIds).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
    }

    @Override
    public BookingDetails getBookingDetails(Long id) {
        BookingDetails details = repository.findById(id)
                .map(BookingDetailsEntityMapper::toModel)
                .map(this::withServices)
                .orElse(null);
        if (details != null) {
            securityContextService.validateStoreAccess(details.getStoreId());
        }
        return details;
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetails addBookingDetails(BookingDetails bookingDetails) {
        securityContextService.validateStoreAccess(bookingDetails.getStoreId());
        securityContextService.requireOperationalStore(bookingDetails.getStoreId());
        bookingDetails.setId(null);
        if (bookingDetails.getBookingStatus() == null) {
            bookingDetails.setBookingStatus(BookingStatus.BOOKING_PLACED.name());
        }
        bookingDetails.setInvoiceId(null);
        subscriptionBookingService.validateNewBooking(bookingDetails);
        Map<Long, java.math.BigDecimal> extras = Map.of();
        if (bookingDetails.getAddOnIds() != null && !bookingDetails.getAddOnIds().isEmpty()) {
            if (bookingDetails.getSubscriptionId() != null || bookingDetails.getSubscriptionSeatId() != null)
                throw new IllegalArgumentException("Add-ons require a paid service booking");
            extras = staffAvailability.addOnPrices(bookingDetails.getStoreId(), bookingDetails.getServiceIds(), bookingDetails.getAddOnIds());
            var ids = new java.util.ArrayList<>(bookingDetails.getServiceIds());
            ids.addAll(extras.keySet());
            bookingDetails.setServiceIds(ids);
        }
        staffAvailability.applyStaffDuration(bookingDetails, null, bookingDetails.getServiceId(), null);
        var assignments = bookingDetails.getServiceStaff();
        if (assignments != null && !assignments.isEmpty()) {
            if (!extras.isEmpty()) throw new IllegalArgumentException("Add-ons share the base professional");
            bookingDetails.setStaffId(assignments.get(bookingDetails.getServiceId()));
        }
        reserveStaff(bookingDetails);
        bookingVisitService.validate(bookingDetails);
        BookingDetailsEntity entity = BookingDetailsEntityMapper.toEntity(bookingDetails);
        BookingDetailsEntity saved = repository.save(entity);
        Map<Long, java.math.BigDecimal> staffPrices = saved.getSubscriptionId() == null
                ? staffAvailability.pricesForStaff(saved.getStoreId(), saved.getStaffId()) : Map.of();
        var bookedPrices = new java.util.HashMap<>(staffPrices);
        bookedPrices.putAll(extras);
        if (assignments != null && !assignments.isEmpty() && saved.getSubscriptionId() == null) {
            bookedPrices.clear();
            for (Long member : new java.util.HashSet<>(assignments.values())) {
                var rates = staffAvailability.pricesForStaff(saved.getStoreId(), member);
                assignments.forEach((service, employee) -> {
                    if (member.equals(employee) && rates.containsKey(service)) bookedPrices.put(service, rates.get(service));
                });
            }
        }
        saveServices(saved.getId(), bookingDetails.getServiceIds(), bookedPrices, assignments);
        if (Boolean.TRUE.equals(bookingDetails.getPayAtBooking())) {
            bookingCompletionInvoiceService.collectAtBooking(saved);
            saved = repository.save(saved);
        }
        BookingDetails created = withServices(BookingDetailsEntityMapper.toModel(saved));
        subscriptionBookingService.onCreated(created);
        return created;
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetails updateBookingDetails(Long id, BookingDetails bookingDetails) {
        repository.lockBooking(id);
        BookingDetailsEntity existing = repository.findById(id).orElse(null);
        if (existing == null) return null;
        securityContextService.validateStoreAccess(existing.getStoreId());
        securityContextService.requireOperationalStore(existing.getStoreId());
        if (bookingDetails.getStoreId() == null) bookingDetails.setStoreId(existing.getStoreId());
        if (!java.util.Objects.equals(existing.getStoreId(), bookingDetails.getStoreId())) {
            securityContextService.requireOperationalStore(bookingDetails.getStoreId());
            securityContextService.validateStoreAccess(bookingDetails.getStoreId());
        }
        var stored = withServices(BookingDetailsEntityMapper.toModel(existing));
        if (bookingDetails.getServiceStaff() != null && !bookingDetails.getServiceStaff().equals(stored.getServiceStaff()))
            throw new IllegalArgumentException("Rebook to change per-service staff");
        if (stored.getServiceStaff() != null && !stored.getServiceStaff().isEmpty()) {
            if (!existing.getStoreId().equals(bookingDetails.getStoreId()))
                throw new IllegalArgumentException("Cannot move a staffed package to another store");
            bookingDetails.setServiceStaff(stored.getServiceStaff());
            bookingDetails.setStaffId(existing.getStaffId());
            bookingDetails.setServiceId(existing.getServiceId());
            bookingDetails.setServiceIds(stored.getServiceIds());
        }
        reserveStaff(bookingDetails);
        BookingDetailsEntity entity = BookingDetailsEntityMapper.toEntity(bookingDetails);
        bookingDetails.setId(id);
        if (bookingDetails.getServiceIds() == null || bookingDetails.getServiceIds().isEmpty()) {
            bookingDetails.setServiceIds(withServices(BookingDetailsEntityMapper.toModel(existing)).getServiceIds());
            bookingDetails.setServiceId(existing.getServiceId());
        }
        if (bookingDetails.getDurationMinutes() == null) bookingDetails.setDurationMinutes(existing.getDurationMinutes());
        staffAvailability.applyStaffDuration(bookingDetails, stored.getServiceIds(), stored.getServiceId(), existing.getDurationMinutes());
        entity.setDurationMinutes(bookingDetails.getDurationMinutes());
        if (bookingDetails.getMeetingLink() == null) {
            bookingDetails.setMeetingLink(existing.getMeetingLink());
        }
        bookingVisitService.validate(bookingDetails);
        entity.setId(id);
        entity.setInvoiceId(existing.getInvoiceId());
        entity.setOrderItemId(existing.getOrderItemId());
        entity.setSubscriptionId(existing.getSubscriptionId());
        entity.setSubscriptionSeatId(existing.getSubscriptionSeatId());
        BookingDetailsEntity saved = repository.save(entity);
        return withServices(BookingDetailsEntityMapper.toModel(saved));
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetails assignPackageStaff(Long id, Map<Long, Long> assignments) {
        repository.lockBooking(id);
        var entity = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        securityContextService.validateStoreAccess(entity.getStoreId());
        securityContextService.requireOperationalStore(entity.getStoreId());
        if (entity.getSubscriptionId() == null || !LifecycleStatuses.blocksSlot(entity.getBookingStatus()))
            throw new IllegalArgumentException("Choose an active package booking");
        if (assignments == null || assignments.isEmpty())
            throw new IllegalArgumentException("Assign every service");
        var booking = withServices(BookingDetailsEntityMapper.toModel(entity));
        booking.setServiceStaff(assignments);
        booking.setStaffId(assignments.get(booking.getServiceId()));
        reserveStaff(booking);
        bookingVisitService.validate(booking);
        for (var row : bookingServiceRepository.findByBookingIdOrderById(id)) {
            row.setStaffId(assignments.get(row.getStoreServiceId()));
            bookingServiceRepository.save(row);
        }
        entity.setStaffId(booking.getStaffId());
        repository.save(entity);
        return booking;
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void deleteBookingDetails(Long id) {
        repository.lockBooking(id);
        repository.findById(id).ifPresent(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            securityContextService.requireOperationalStore(entity.getStoreId());
            bookingCompletionInvoiceService.refundPrepaid(entity);
            subscriptionBookingService.onDeleted(id);
            bookingServiceRepository.deleteByBookingId(id);
            repository.deleteById(id);
        });
    }

    @Override
    public List<BookingDetails> getBookingsByStoreId(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return withServices(repository.findByStoreId(storeId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
    }

    @Override
    public List<BookingDetails> getBookingsByCustomerId(Long customerId) {
        List<BookingDetails> bookings = withServices(repository.findByCustomerId(customerId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
        List<Long> accessible = securityContextService.getAccessibleStoreIds();
        if (accessible == null) {
            return bookings;
        }
        return bookings.stream()
                .filter(b -> b.getStoreId() != null && accessible.contains(b.getStoreId()))
                .collect(Collectors.toList());
    }

    @Override
    public List<BookingDetails> getBookingsByStoreAndStatus(Long storeId, String status) {
        securityContextService.validateStoreAccess(storeId);
        return withServices(repository.findByStoreIdAndBookingStatus(storeId, LifecycleStatuses.booking(status)).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
    }

    @Override
    public List<BookingDetails> getBookingsByStoreAndDateRange(Long storeId, Date startDate, Date endDate) {
        securityContextService.validateStoreAccess(storeId);
        return withServices(repository.findByStoreIdAndAppointmentDateBetween(storeId, startDate, endDate).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
    }

    @Override
    public List<BookingDetails> getBookingsByStaffId(Long staffId) {
        List<BookingDetails> bookings = withServices(repository.findByStaffId(staffId).stream()
                .map(BookingDetailsEntityMapper::toModel)
                .collect(Collectors.toList()));
        List<Long> accessible = securityContextService.getAccessibleStoreIds();
        if (accessible == null) {
            return bookings;
        }
        return bookings.stream()
                .filter(b -> b.getStoreId() != null && accessible.contains(b.getStoreId()))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetails updateBookingStatus(Long id, String status) {
        repository.lockBooking(id);
        return repository.findById(id).map(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            securityContextService.requireOperationalStore(entity.getStoreId());
            String canonical = LifecycleStatuses.booking(status);
            try {
                BookingStatus.valueOf(canonical);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid booking status: " + status);
            }
            if (!BookingStatus.CANCELLED.name().equals(canonical)) {
                var current = withServices(BookingDetailsEntityMapper.toModel(entity));
                reserveStaff(current);
                if (LifecycleStatuses.blocksSlot(canonical) && !LifecycleStatuses.blocksSlot(entity.getBookingStatus()))
                    bookingVisitService.validate(current);
            }
            entity.setBookingStatus(canonical);
            if (LifecycleStatuses.closesBookingWork(canonical)) {
                bookingCompletionInvoiceService.attach(entity);
            } else if (BookingStatus.CANCELLED.name().equals(canonical)) {
                bookingCompletionInvoiceService.refundPrepaid(entity);
            }
            BookingDetailsEntity saved = repository.save(entity);
            subscriptionBookingService.onStatusChange(id, status);
            notices.notifyBooking(id, canonical);
            return withServices(BookingDetailsEntityMapper.toModel(saved));
        }).orElse(null);
    }

    private void reserveStaff(BookingDetails booking) {
        bookingVisitService.lockEmployees(booking);
        if (booking.getServiceStaff() == null || booking.getServiceStaff().isEmpty()) {
            securityContextService.requireBookingStaff(booking.getStoreId(), booking.getStaffId());
        } else {
            for (Long member : new java.util.TreeSet<>(booking.getServiceStaff().values()))
                securityContextService.requireBookingStaff(booking.getStoreId(), member);
        }
    }

    private void saveServices(Long bookingId, List<Long> serviceIds, Map<Long, java.math.BigDecimal> staffPrices,
                              Map<Long,Long> assignments) {
        if (bookingId == null || serviceIds == null) {
            return;
        }
        for (Long serviceId : serviceIds) {
            BookingServiceEntity row = new BookingServiceEntity();
            row.setBookingId(bookingId);
            row.setStoreServiceId(serviceId);
            row.setStaffPrice(staffPrices.get(serviceId));
            if (assignments != null) row.setStaffId(assignments.get(serviceId));
            bookingServiceRepository.save(row);
        }
    }

    private BookingDetails withServices(BookingDetails booking) {
        if (booking == null) {
            return null;
        }
        return withServices(List.of(booking)).get(0);
    }

    private List<BookingDetails> withServices(List<BookingDetails> bookings) {
        if (bookings == null || bookings.isEmpty()) {
            return bookings;
        }
        List<Long> bookingIds = bookings.stream().map(BookingDetails::getId).filter(java.util.Objects::nonNull).toList();
        Map<Long, Map<Long,Long>> assignments = new LinkedHashMap<>();
        Map<Long, List<Long>> services = new LinkedHashMap<>();
        if (!bookingIds.isEmpty()) {
            for (BookingServiceEntity row : bookingServiceRepository.findByBookingIdIn(bookingIds)) {
                if (row.getStaffId() != null)
                    assignments.computeIfAbsent(row.getBookingId(), key -> new LinkedHashMap<>()).put(row.getStoreServiceId(), row.getStaffId());
                services.computeIfAbsent(row.getBookingId(), key -> new ArrayList<>()).add(row.getStoreServiceId());
            }
        }
        for (BookingDetails booking : bookings) {
            List<Long> ids = services.getOrDefault(booking.getId(), List.of());
            if (ids.isEmpty() && booking.getServiceId() != null) {
                ids = List.of(booking.getServiceId());
            }
            booking.setServiceIds(ids);
            booking.setServiceStaff(assignments.get(booking.getId()));
            if (booking.getServiceId() == null && !ids.isEmpty()) {
                booking.setServiceId(ids.get(0));
            }
        }
        return bookings;
    }
}
