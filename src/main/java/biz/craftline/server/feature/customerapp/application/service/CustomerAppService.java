package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.customerapp.api.dto.CustomerBookingRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerEmployeeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerHomeDTO;
import biz.craftline.server.feature.customerapp.api.dto.CustomerRescheduleRequest;
import biz.craftline.server.feature.customerapp.api.dto.CustomerSlotDTO;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.ordermanagement.api.mapper.BookingDetailsDTOMapper;
import biz.craftline.server.feature.ordermanagement.application.service.BookingDetailsNameEnricher;
import biz.craftline.server.feature.ordermanagement.application.service.BookingVisitService;
import biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingServiceEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.BookingDetailsEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingServiceRepository;
import biz.craftline.server.feature.subscriptionmanagement.application.service.SubscriptionBookingService;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionEntitlementRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionVisitRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CustomerAppService {
    private static final LocalTime DAY_START = LocalTime.of(9, 0);
    private static final LocalTime DAY_END = LocalTime.of(18, 0);
    private static final int SLOT_MINUTES = 30;

    private final CustomerCatalog catalog;
    private final biz.craftline.server.feature.customermanagement.infra.mapper.CustomerEntityMapper customerMapper;
    private final SecurityContextService securityContextService;
    private final CustomerRepository customerRepository;
    private final CustomerSubscriptionSeatRepository seatRepository;
    private final CustomerSubscriptionEntitlementRepository entitlementRepository;
    private final CustomerSubscriptionVisitRepository visitRepository;
    private final StoreSubscriptionPackageRepository packageRepository;
    private final StoreRepository storeRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final MembershipRepository membershipRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final BookingDetailsRepository bookingDetailsRepository;
    private final BookingServiceRepository bookingServiceRepository;
    private final BookingDetailsNameEnricher bookingDetailsNameEnricher;
    private final SubscriptionBookingService subscriptionBookingService;
    private final CapabilityEngine capabilities;
    private final BookingVisitService bookingVisitService;
    private final biz.craftline.server.feature.sharedops.SchedulingService scheduling;
    private final biz.craftline.server.feature.sharedops.CustomerNoticeService notices;
    private final biz.craftline.server.feature.sharedops.StaffAvailabilityService staffAvailability;

    @Transactional(readOnly = true)
    public CustomerHomeDTO home() {
        Long userId = securityContextService.getCurrentUserId();
        List<CustomerEntity> customers = linkedCustomers(userId);
        CustomerHomeDTO home = new CustomerHomeDTO();
        home.setCustomerName(customers.stream().map(this::customerName).filter(name -> !name.isBlank()).findFirst().orElse("Customer"));
        Set<Long> seenSubscriptions = new LinkedHashSet<>();
        for (CustomerSubscriptionSeatEntity seat : linkedSeats(userId, customers)) {
            CustomerSubscriptionEntity sold = seat.getSubscription();
            if (sold == null || !seenSubscriptions.add(sold.getId())) {
                continue;
            }
            home.getSubscriptions().add(toSubscriptionView(sold, seat));
        }
        for (var term : home.getSubscriptions()) {
            if (!seenSubscriptions.contains(term.getPreviousSubscriptionId())) term.setPreviousSubscriptionId(null);
        }
        home.getSubscriptions().sort(java.util.Comparator.comparing(
                CustomerHomeDTO.CustomerSubscriptionViewDTO::getStartDate,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        List<BookingDetailsDTO> bookings = new ArrayList<>();
        for (CustomerEntity customer : customers) {
            for (BookingDetailsEntity entity : bookingDetailsRepository.findByCustomerId(customer.getId())) {
                bookings.add(named(withServices(BookingDetailsEntityMapper.toModel(entity))));
            }
        }
        var names = new java.util.HashMap<Long, String>();
        for (var booking : bookings) {
            if (booking.getStoreId() != null) booking.setStoreName(names.computeIfAbsent(booking.getStoreId(),
                    id -> storeRepository.findById(id).map(StoreEntity::getStoreName).orElse("Store")));
        }
        bookings.sort(java.util.Comparator.comparing(BookingDetailsDTO::getId).reversed());
        home.setBookings(bookings);
        if (!bookings.isEmpty()) {
            var visible = bookings.stream().map(BookingDetailsDTO::getId).collect(java.util.stream.Collectors.toSet());
            jdbc.query("SELECT booking_id, rating, feedback FROM customer_visit_feedback WHERE user_id = ?", rs -> {
                long id = rs.getLong("booking_id");
                if (visible.contains(id)) {
                    home.getVisitFeedback().put(id, new CustomerHomeDTO.VisitFeedback(
                            rs.getInt("rating"), rs.getString("feedback")));
                }
            }, userId);
        }
        return home;
    }

    @Transactional(readOnly = true)
    public List<CustomerSlotDTO> slots(Long storeId, String date, Integer durationMinutes) {
        return slots(storeId, date, durationMinutes, null, null);
    }

    @Transactional(readOnly = true)
    public List<CustomerSlotDTO> slots(Long storeId, String date, Integer durationMinutes, Long serviceId) {
        return slots(storeId, date, durationMinutes, serviceId, null);
    }

    @Transactional(readOnly = true)
    public List<CustomerSlotDTO> slots(Long storeId, String date, Integer durationMinutes, Long serviceId, List<Long> addOnIds) {
        requireBookableStore(storeId, serviceId);
        LocalDate day = parseDate(date);
        int duration = visitMinutes(storeId, serviceId, addOnIds, durationMinutes);
        capabilities.checkBooking(storeId, "STORE", duration);
        if (duration > 540 || day.isBefore(LocalDate.now())) return List.of();
        var hours = scheduling.window(storeId);
        List<Long> serviceIds = visitServices(serviceId, addOnIds);
        List<CustomerSlotDTO> slots = new ArrayList<>();
        for (int second = hours.start().toSecondOfDay(); second + duration * 60 <= hours.end().toSecondOfDay();
                second += SLOT_MINUTES * 60) {
            LocalTime time = LocalTime.ofSecondOfDay(second);
            if (day.equals(LocalDate.now()) && !time.isAfter(LocalTime.now())) {
                continue;
            }
            slots.add(new CustomerSlotDTO(time.toString().substring(0, 5), slotAvailable(storeId, day, time, duration, null, serviceIds)));
        }
        return slots.stream().filter(CustomerSlotDTO::isAvailable).toList();
    }

    @Transactional(readOnly = true)
    public List<CustomerEmployeeDTO> employees(Long storeId, String date, String time, Integer durationMinutes) {
        return employees(storeId, date, time, durationMinutes, null, null);
    }

    @Transactional(readOnly = true)
    public List<CustomerEmployeeDTO> employees(Long storeId, String date, String time, Integer durationMinutes, Long serviceId) {
        return employees(storeId, date, time, durationMinutes, serviceId, null);
    }

    @Transactional(readOnly = true)
    public List<CustomerEmployeeDTO> employees(Long storeId, String date, String time, Integer durationMinutes, Long serviceId, List<Long> addOnIds) {
        requireBookableStore(storeId, serviceId);
        StoreEntity store = requireStore(storeId);
        if (!Boolean.TRUE.equals(store.getCustomerMayChooseEmployee())) {
            return List.of();
        }
        LocalDate day = parseDate(date);
        LocalTime start = parseTime(time);
        int duration = visitMinutes(storeId, serviceId, addOnIds, durationMinutes);
        capabilities.checkBooking(storeId, "STORE", duration);
        List<Long> serviceIds = visitServices(serviceId, addOnIds);
        List<CustomerEmployeeDTO> free = new ArrayList<>();
        var prices = staffAvailability.pricesForService(storeId, serviceId);
        for (MembershipEntity membership : storeEmployees(storeId)) {
            if (employeeFree(storeId, membership.getId(), day, start, duration, null, serviceIds)) {
                var price = prices.get(membership.getId());
                free.add(new CustomerEmployeeDTO(membership.getId(), employeeName(membership),
                        price == null ? null : price.doubleValue()));
            }
        }
        return free;
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetailsDTO book(CustomerBookingRequest request) {
        if (request != null && request.getStoreId() != null && request.getSubscriptionSeatId() == null) {
            return bookService(request);
        }
        if (request == null || request.getSubscriptionSeatId() == null) {
            throw new IllegalArgumentException("subscriptionSeatId is required");
        }
        if (request.getAddOnIds() != null && !request.getAddOnIds().isEmpty())
            throw new IllegalArgumentException("Add-ons require a paid service booking");
        CustomerSubscriptionSeatEntity seat = requireOwnSeat(request.getSubscriptionSeatId());
        CustomerSubscriptionEntity sold = seat.getSubscription();
        StoreEntity store = requireStore(sold.getStoreId());
        BookingDetails booking = new BookingDetails();
        booking.setStoreId(sold.getStoreId());
        booking.setCustomerId(seat.getCustomerId());
        booking.setSubscriptionId(sold.getId());
        booking.setSubscriptionSeatId(seat.getId());
        booking.setServiceIds(request.getServiceIds());
        LocalDate day = parseDate(request.getAppointmentDate());
        LocalTime start = parseTime(request.getAppointmentTime());
        int duration = packageMinutes(request, seat);
        checkTime(store.getId(), day, start, duration);
        if (day.isBefore(sold.getStartDate()) || day.isAfter(sold.getEndDate()))
            throw new IllegalArgumentException("Choose a date within the subscription period");
        if (scheduling.occupiedByHold(store.getId(), day, start, duration, securityContextService.getCurrentUserId()))
            throw new IllegalArgumentException("Choose another time");
        booking.setAppointmentDate(toDate(day));
        booking.setAppointmentTime(start.toString().substring(0, 5));
        booking.setLocationType(request.getLocationType());
        booking.setAddress("HOME".equalsIgnoreCase(request.getLocationType()) ? request.getAddress() : null);
        booking.setDurationMinutes(duration);
        booking.setBookingStatus("BOOKING_PLACED");
        booking.setStaffId(resolveStaff(store, request.getStaffId(), day, start, duration, null, request.getServiceIds()));
        subscriptionBookingService.validateNewBooking(booking);
        bookingVisitService.lockEmployees(booking);
        bookingVisitService.validate(booking);
        BookingDetailsEntity saved = bookingDetailsRepository.save(BookingDetailsEntityMapper.toEntity(booking));
        saveServices(saved.getId(), booking.getServiceIds());
        BookingDetails created = withServices(BookingDetailsEntityMapper.toModel(saved));
        subscriptionBookingService.onCreated(created);
        notices.notifyBooking(saved.getId(), "BOOKING_PLACED");
        scheduling.releaseOwnHold(sold.getStoreId());
        return named(created);
    }

    public List<biz.craftline.server.feature.sharedops.StaffAvailabilityService.AddOn> addOns(Long storeId, Long serviceId) {
        requireBookableStore(storeId, serviceId);
        return staffAvailability.addOns(storeId, serviceId);
    }

    private List<Long> visitServices(Long serviceId, List<Long> addOnIds) {
        if (serviceId == null) return List.of();
        var ids = new ArrayList<Long>();
        ids.add(serviceId);
        if (addOnIds != null) ids.addAll(addOnIds);
        return ids;
    }

    private int visitMinutes(Long storeId, Long serviceId, List<Long> addOnIds, Integer durationMinutes) {
        int duration = durationMinutes == null || durationMinutes < 1 ? SLOT_MINUTES : durationMinutes;
        if (serviceId != null && addOnIds != null && !addOnIds.isEmpty()) {
            duration = staffAvailability.paidMinutes(storeId, serviceId, addOnIds, serviceMinutes(storeId, serviceId));
        }
        return duration;
    }

    private int serviceMinutes(Long storeId, Long serviceId) {
        var minutes = jdbc.queryForList("""
                SELECT b.duration FROM store_offered_service s
                JOIN business_service b ON b.id=s.business_service_id AND b.business_id=s.business_id
                WHERE s.store_id=? AND s.id=?
                """, Long.class, storeId, serviceId);
        if (minutes.isEmpty() || minutes.get(0) == null || minutes.get(0) < 1) return SLOT_MINUTES;
        return (int) Math.min(minutes.get(0), 541L);
    }

    int packageMinutes(CustomerBookingRequest request, CustomerSubscriptionSeatEntity seat) {
        var ids = request.getServiceIds();
        if (ids == null || ids.isEmpty() || ids.stream().anyMatch(Objects::isNull) || new java.util.HashSet<>(ids).size() != ids.size())
            throw new IllegalArgumentException("Choose distinct package services");
        Long store = seat.getSubscription().getStoreId();
        if (request.getPreviousBookingId() != null) {
            var previous = requireOwnBooking(request.getPreviousBookingId());
            if (!Objects.equals(previous.getStoreId(), store)
                    || !Objects.equals(previous.getSubscriptionSeatId(), seat.getId())
                    || !biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses
                            .closesBookingWork(previous.getBookingStatus())
                    || !withServices(BookingDetailsEntityMapper.toModel(previous)).getServiceIds().equals(ids)) {
                throw new IllegalArgumentException("Choose the original completed package visit");
            }
            if (previous.getDurationMinutes() != null && previous.getDurationMinutes() > 0)
                return previous.getDurationMinutes();
        }
        return ids.stream().mapToInt(id -> serviceMinutes(store, id)).sum();
    }

    private BookingDetailsDTO bookService(CustomerBookingRequest request) {
        if (request.getServiceIds() == null || request.getServiceIds().size() != 1)
            throw new IllegalArgumentException("Choose one service");
        Long storeId = request.getStoreId();
        if (!Integer.valueOf(1).equals(storeRepository.lockSalesStatus(storeId)))
            throw new IllegalArgumentException("Store unavailable");
        var link = catalog.requireServiceCustomer(storeId, request.getServiceIds().get(0), request.getSearch());
        var offer = catalog.requireOffer(link.store(), "SERVICE", request.getServiceIds().get(0));
        if (!offer.available()) throw new IllegalArgumentException("Service unavailable");
        LocalDate day = parseDate(request.getAppointmentDate());
        LocalTime time = parseTime(request.getAppointmentTime());
        var services = new ArrayList<>(request.getServiceIds());
        java.util.Map<Long,java.math.BigDecimal> extras = java.util.Map.of();
        if (request.getAddOnIds() != null && !request.getAddOnIds().isEmpty()) {
            extras = staffAvailability.addOnPrices(storeId, services, request.getAddOnIds());
            services.addAll(extras.keySet());
        }
        int duration = offer.minutes();
        if (request.getAddOnIds() != null && !request.getAddOnIds().isEmpty())
            duration = staffAvailability.paidMinutes(storeId, offer.key().id(), request.getAddOnIds(), duration);
        checkTime(storeId, day, time, duration);
        if (!slotAvailable(storeId, day, time, duration, null, services))
            throw new IllegalArgumentException("Choose another time");
        BookingDetails booking = new BookingDetails();
        booking.setStoreId(storeId);
        booking.setCustomerId(link.customer().getId());
        booking.setServiceId(offer.key().id());
        booking.setServiceIds(services);
        booking.setAppointmentDate(toDate(day));
        booking.setAppointmentTime(time.toString());
        booking.setLocationType(request.getLocationType());
        booking.setAddress("HOME".equalsIgnoreCase(request.getLocationType()) ? request.getAddress() : null);
        booking.setDurationMinutes(duration);
        booking.setBookingStatus("BOOKING_PLACED");
        booking.setStaffId(resolveStaff(link.store(), request.getStaffId(), day, time, duration, null, services));
        bookingVisitService.lockEmployees(booking);
        bookingVisitService.validate(booking, customerMapper.toDomain(link.customer()));
        var saved = bookingDetailsRepository.save(BookingDetailsEntityMapper.toEntity(booking));
        var bookedPrices = new java.util.HashMap<>(staffAvailability.pricesForStaff(storeId, saved.getStaffId()));
        bookedPrices.putAll(extras);
        saveServices(saved.getId(), booking.getServiceIds(), bookedPrices);
        notices.notifyBooking(saved.getId(), "BOOKING_PLACED");
        scheduling.releaseOwnHold(storeId);
        return named(withServices(BookingDetailsEntityMapper.toModel(saved)));
    }

    static void checkTime(LocalDate day, LocalTime time, int duration) {
        checkTime(day, time, duration, DAY_START, DAY_END);
    }

    void checkTime(Long storeId, LocalDate day, LocalTime time, int duration) {
        var hours = scheduling.window(storeId);
        checkTime(day, time, duration, hours.start(), hours.end());
    }

    static void checkTime(LocalDate day, LocalTime time, int duration, LocalTime start, LocalTime end) {
        if (!LocalDateTime.of(day, time).isAfter(LocalDateTime.now()) || time.isBefore(start)
                || time.getMinute() % SLOT_MINUTES != 0 || duration < 1 || duration > 540
                || time.toSecondOfDay() + duration * 60 > end.toSecondOfDay())
            throw new IllegalArgumentException("Choose an available future appointment");
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetailsDTO cancel(Long bookingId) {
        bookingDetailsRepository.lockBooking(bookingId);
        BookingDetailsEntity entity = requireOwnBooking(bookingId);
        requireChangeWindow(entity);
        if (!biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.customerCanChange(entity.getBookingStatus())) {
            throw new IllegalArgumentException("This booking cannot be cancelled");
        }
        if (entity.getOrderItemId() != null && entity.getInvoiceId() == null) {
            throw new IllegalArgumentException("This booking is prepaid. Contact the store to cancel it and get a refund.");
        }
        entity.setBookingStatus("CANCELLED");
        BookingDetailsEntity saved = bookingDetailsRepository.save(entity);
        subscriptionBookingService.onStatusChange(bookingId, "CANCELLED");
        notices.notifyBooking(bookingId, "CANCELLED");
        return named(withServices(BookingDetailsEntityMapper.toModel(saved)));
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public BookingDetailsDTO reschedule(Long bookingId, CustomerRescheduleRequest request) {
        bookingDetailsRepository.lockBooking(bookingId);
        BookingDetailsEntity entity = requireOwnBooking(bookingId);
        requireChangeWindow(entity);
        if (!biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.customerCanChange(entity.getBookingStatus())) {
            throw new IllegalArgumentException("This booking cannot be rescheduled");
        }
        StoreEntity store = requireStore(entity.getStoreId());
        BookingDetails booking = withServices(BookingDetailsEntityMapper.toModel(entity));
        booking.setAppointmentDate(toDate(parseDate(request.getAppointmentDate())));
        booking.setAppointmentTime(parseTime(request.getAppointmentTime()).toString().substring(0, 5));
        if (request.getLocationType() != null) {
            booking.setLocationType(request.getLocationType());
        }
        if (request.getAddress() != null) {
            booking.setAddress(request.getAddress());
        }
        LocalDate newDay = parseDate(request.getAppointmentDate());
        LocalTime newTime = parseTime(request.getAppointmentTime());
        int length = booking.getDurationMinutes() == null ? SLOT_MINUTES : booking.getDurationMinutes();
        if (booking.getServiceStaff() == null || booking.getServiceStaff().isEmpty()) {
            booking.setStaffId(request.getStaffId() != null
                    ? resolveStaff(store, request.getStaffId(), newDay, newTime, length, booking.getId(), booking.getServiceIds())
                    : keepStaff(store, entity.getStaffId(), newDay, newTime, length, booking.getId(), booking.getServiceIds()));
        } else {
            if (request.getStaffId() != null && !request.getStaffId().equals(entity.getStaffId()))
                throw new IllegalArgumentException("Keep the package professionals when rescheduling");
            var active = storeEmployees(store.getId()).stream().map(e -> e.getId()).toList();
            if (!active.containsAll(booking.getServiceStaff().values()))
                throw new IllegalArgumentException("A package professional is no longer available");
        }
        bookingVisitService.lockEmployees(booking);
        if (booking.getSubscriptionId() == null) {
            int minutes = booking.getDurationMinutes() == null ? SLOT_MINUTES : booking.getDurationMinutes();
            checkTime(entity.getStoreId(), parseDate(request.getAppointmentDate()), parseTime(request.getAppointmentTime()), minutes);
            var customer = linkedCustomers(securityContextService.getCurrentUserId()).stream()
                    .filter(c -> c.getId().equals(entity.getCustomerId())).findFirst().orElseThrow();
            bookingVisitService.validate(booking, customerMapper.toDomain(customer));
        } else {
            bookingVisitService.validate(booking);
        }
        entity.setAppointmentDate(booking.getAppointmentDate());
        entity.setAppointmentTime(booking.getAppointmentTime());
        entity.setLocationType(booking.getLocationType());
        entity.setAddress(booking.getAddress());
        if (entity.getSubscriptionId() == null && entity.getOrderItemId() == null
                && !Objects.equals(entity.getStaffId(), booking.getStaffId())) {
            var prices = staffAvailability.pricesForStaff(entity.getStoreId(), booking.getStaffId());
            for (BookingServiceEntity row : bookingServiceRepository.findByBookingIdOrderById(entity.getId())) {
                row.setStaffPrice(prices.get(row.getStoreServiceId()));
                bookingServiceRepository.save(row);
            }
        }
        entity.setStaffId(booking.getStaffId());
        entity.setBookingStatus("RESCHEDULED");
        BookingDetailsEntity saved = bookingDetailsRepository.save(entity);
        notices.notifyBooking(saved.getId(), "RESCHEDULED");
        return named(withServices(BookingDetailsEntityMapper.toModel(saved)));
    }

    /** Keeps the assigned employee on a rescheduled visit when they are still free. */
    private Long keepStaff(StoreEntity store, Long staffId, LocalDate day, LocalTime start, int duration,
                           Long bookingId, List<Long> serviceIds) {
        if (staffId == null || !Boolean.TRUE.equals(store.getCustomerMayChooseEmployee())) return null;
        boolean assigned = storeEmployees(store.getId()).stream().anyMatch(employee -> Objects.equals(employee.getId(), staffId));
        return assigned && employeeFree(store.getId(), staffId, day, start, duration, bookingId, serviceIds) ? staffId : null;
    }

    private Long resolveStaff(StoreEntity store, Long requestedStaffId, LocalDate day, LocalTime start, int duration,
                              Long bookingId, List<Long> serviceIds) {
        if (!Boolean.TRUE.equals(store.getCustomerMayChooseEmployee())) {
            return null;
        }
        if (requestedStaffId == null) {
            return null;
        }
        boolean assigned = storeEmployees(store.getId()).stream().anyMatch(employee -> Objects.equals(employee.getId(), requestedStaffId));
        if (!assigned) {
            throw new IllegalArgumentException("Choose an active employee assigned to this store");
        }
        staffAvailability.requireWork(store.getId(), requestedStaffId, day, start, duration, serviceIds);
        if (!employeeFree(store.getId(), requestedStaffId, day, start, duration, bookingId, serviceIds)) {
            throw new IllegalArgumentException("This employee is already booked in that time slot");
        }
        return requestedStaffId;
    }

    private boolean slotAvailable(Long storeId, LocalDate day, LocalTime start, int duration, Long bookingId, List<Long> serviceIds) {
        if (scheduling.occupiedByHold(storeId, day, start, duration, securityContextService.getCurrentUserId())) {
            return false;
        }
        List<MembershipEntity> employees = storeEmployees(storeId);
        if (employees.isEmpty()) {
            return true;
        }
        return employees.stream().anyMatch(employee -> employeeFree(storeId, employee.getId(), day, start, duration, bookingId, serviceIds));
    }

    private boolean employeeFree(Long storeId, Long staffId, LocalDate day, LocalTime start, int duration, Long bookingId,
                                 List<Long> serviceIds) {
        if (!staffAvailability.canWork(storeId, staffId, day, start, duration, serviceIds)) {
            return false;
        }
        BookingDetails probe = new BookingDetails();
        probe.setId(bookingId);
        probe.setStoreId(storeId);
        probe.setStaffId(staffId);
        probe.setAppointmentDate(toDate(day));
        probe.setAppointmentTime(start.toString().substring(0, 5));
        probe.setDurationMinutes(duration);
        return bookingVisitService.isStaffFree(probe);
    }

    private void requireChangeWindow(BookingDetailsEntity entity) {
        StoreEntity store = requireStore(entity.getStoreId());
        int hours = store.getCustomerCancelHours() == null ? 2 : store.getCustomerCancelHours();
        LocalDateTime appointment = LocalDateTime.of(toLocalDate(entity.getAppointmentDate()), parseTime(entity.getAppointmentTime()));
        if (LocalDateTime.now().isAfter(appointment.minusHours(hours))) {
            throw new IllegalArgumentException("This booking can no longer be changed");
        }
    }

    private CustomerSubscriptionSeatEntity requireOwnSeat(Long seatId) {
        CustomerSubscriptionSeatEntity seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription seat not found"));
        Long userId = securityContextService.getCurrentUserId();
        boolean owns = Objects.equals(seat.getUserId(), userId)
                || linkedCustomers(userId).stream().anyMatch(customer -> Objects.equals(customer.getId(), seat.getCustomerId()));
        if (!owns) {
            throw new AccessDeniedException("This subscription belongs to another customer");
        }
        return seat;
    }

    @Transactional
    public CustomerHomeDTO.VisitFeedback saveFeedback(Long bookingId, CustomerHomeDTO.VisitFeedback input) {
        bookingDetailsRepository.lockBooking(bookingId);
        var booking = requireOwnBooking(bookingId);
        if (!biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses
                .closesBookingWork(booking.getBookingStatus())) {
            throw new IllegalArgumentException("Only completed visits can be rated");
        }
        if (input == null || input.rating() == null || input.rating() < 1 || input.rating() > 5) {
            throw new IllegalArgumentException("Choose a rating from 1 to 5");
        }
        String comment = input.comment() == null ? "" : input.comment().strip();
        if (comment.length() > 1000) throw new IllegalArgumentException("Feedback exceeds 1000 characters");
        Long userId = securityContextService.getCurrentUserId();
        // The booking lock serializes first submissions and edits, including concurrent tabs.
        var authors = jdbc.queryForList("SELECT user_id FROM customer_visit_feedback WHERE booking_id = ?",
                Long.class, bookingId);
        if (authors.isEmpty()) {
            jdbc.update("INSERT INTO customer_visit_feedback (booking_id,user_id,rating,feedback) VALUES (?,?,?,?)",
                    bookingId, userId, input.rating(), comment);
        } else {
            if (!userId.equals(authors.get(0))) throw new AccessDeniedException("Feedback belongs to another customer");
            jdbc.update("UPDATE customer_visit_feedback SET rating = ?, feedback = ? WHERE booking_id = ? AND user_id = ?",
                    input.rating(), comment, bookingId, userId);
        }
        return new CustomerHomeDTO.VisitFeedback(input.rating(), comment);
    }

    private BookingDetailsEntity requireOwnBooking(Long bookingId) {
        BookingDetailsEntity entity = bookingDetailsRepository.findById(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        boolean owns = linkedCustomers(securityContextService.getCurrentUserId()).stream()
                .anyMatch(customer -> Objects.equals(customer.getId(), entity.getCustomerId()));
        if (!owns) {
            throw new AccessDeniedException("This booking belongs to another customer");
        }
        return entity;
    }

    private void requireBookableStore(Long storeId, Long serviceId) {
        try {
            requireLinkedStore(storeId);
        } catch (AccessDeniedException ex) {
            if (serviceId == null) throw ex;
            catalog.requireDiscoverableService(storeId, serviceId);
        }
    }

    private void requireLinkedStore(Long storeId) {
        boolean linked = linkedSeats(securityContextService.getCurrentUserId(), linkedCustomers(securityContextService.getCurrentUserId()))
                .stream()
                .anyMatch(seat -> seat.getSubscription() != null && Objects.equals(seat.getSubscription().getStoreId(), storeId));
        if (!linked) {
            catalog.requireLink(storeId);
        }
    }

    private List<CustomerEntity> linkedCustomers(Long userId) {
        return customerRepository.findByUserId(userId);
    }

    private List<CustomerSubscriptionSeatEntity> linkedSeats(Long userId, List<CustomerEntity> customers) {
        LinkedHashSet<CustomerSubscriptionSeatEntity> seats = new LinkedHashSet<>(seatRepository.findByUserId(userId));
        for (CustomerEntity customer : customers) {
            seats.addAll(seatRepository.findByCustomerId(customer.getId()));
        }
        return new ArrayList<>(seats);
    }

    private CustomerHomeDTO.CustomerSubscriptionViewDTO toSubscriptionView(CustomerSubscriptionEntity sold, CustomerSubscriptionSeatEntity ownSeat) {
        StoreEntity store = storeRepository.findById(sold.getStoreId()).orElse(null);
        CustomerHomeDTO.CustomerSubscriptionViewDTO dto = new CustomerHomeDTO.CustomerSubscriptionViewDTO();
        dto.setId(sold.getId());
        dto.setStoreId(sold.getStoreId());
        dto.setStoreName(store == null ? null : store.getStoreName());
        packageRepository.findById(sold.getPackageId()).map(StoreSubscriptionPackageEntity::getName).ifPresent(dto::setPackageName);
        dto.setPreviousSubscriptionId(sold.getPreviousSubscriptionId());
        if (sold.getCreatedAt() != null) dto.setPurchasedOn(sold.getCreatedAt().toLocalDateTime().toLocalDate());
        boolean expired = "ACTIVE".equals(sold.getStatus()) && sold.getEndDate() != null && sold.getEndDate().isBefore(LocalDate.now());
        dto.setStatus(expired ? "EXPIRED" : sold.getStatus());
        dto.setStartDate(sold.getStartDate());
        dto.setEndDate(sold.getEndDate());
        dto.setAcceptedTerms(sold.getAcceptedTerms());
        dto.setSeatCount(sold.getSeatCount());
        dto.setSeatId(ownSeat.getId());
        dto.setCustomerId(ownSeat.getCustomerId());
        dto.setCustomerMayChooseEmployee(store != null && Boolean.TRUE.equals(store.getCustomerMayChooseEmployee()));
        dto.setCustomerCancelHours(store == null || store.getCustomerCancelHours() == null ? 2 : store.getCustomerCancelHours());
        for (CustomerSubscriptionSeatEntity seat : seatRepository.findBySubscription_IdOrderBySeatNumberAsc(sold.getId())) {
            CustomerHomeDTO.SeatViewDTO seatDto = new CustomerHomeDTO.SeatViewDTO();
            seatDto.setId(seat.getId());
            seatDto.setCustomerId(seat.getCustomerId());
            seatDto.setSeatNumber(seat.getSeatNumber());
            customerRepository.findById(seat.getCustomerId()).ifPresent(customer -> seatDto.setCustomerName(customerName(customer)));
            dto.getSeats().add(seatDto);
        }
        // Balances belong to the whole plan. Only expose booking references for this customer's seat.
        var used = new java.util.HashMap<Long, Integer>();
        var reserved = new java.util.HashMap<Long, Integer>();
        for (var entry : visitRepository.findBySubscriptionId(sold.getId())) {
            Long serviceId = entry.getStoreServiceId();
            if ("CONSUMED".equals(entry.getStatus())) used.merge(serviceId, 1, Integer::sum);
            if ("RESERVED".equals(entry.getStatus())) reserved.merge(serviceId, 1, Integer::sum);
            if (ownSeat.getId() != null && ownSeat.getId().equals(entry.getSeatId())) {
                dto.getHistory().add(new CustomerHomeDTO.VisitEntry(entry.getBookingId(), serviceId, entry.getStatus()));
            }
        }
        for (CustomerSubscriptionEntitlementEntity row : entitlementRepository.findBySubscription_Id(sold.getId())) {
            CustomerHomeDTO.VisitViewDTO visit = new CustomerHomeDTO.VisitViewDTO();
            visit.setStoreServiceId(row.getStoreServiceId());
            visit.setUnlimited(row.getUnlimited());
            visit.setRemainingVisits(row.getRemainingVisits());
            int pending = reserved.getOrDefault(row.getStoreServiceId(), 0);
            visit.setReservedVisits(pending);
            visit.setVisitQuota(row.getVisitQuota());
            visit.setUsedVisits(used.getOrDefault(row.getStoreServiceId(), 0));
            if (!Boolean.TRUE.equals(row.getUnlimited()) && row.getRemainingVisits() != null)
                visit.setAvailableVisits(Math.max(0, row.getRemainingVisits() - pending));
            servicesOfferedByStoreRepository.findById(row.getStoreServiceId()).ifPresent(offering -> {
                visit.setServiceName(offering.getAliasName());
                visit.setDurationMinutes(serviceMinutes(sold.getStoreId(), row.getStoreServiceId()));
                visit.setVisitLocation(offering.getVisitLocation());
            });
            dto.getVisits().add(visit);
        }
        return dto;
    }

    private List<MembershipEntity> storeEmployees(Long storeId) {
        return membershipRepository.findBookableStaff(storeId).stream()
                .filter(MembershipEntity::isActive)
                .toList();
    }

    private StoreEntity requireStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found"));
    }

    private BookingDetails withServices(BookingDetails booking) {
        var rows = bookingServiceRepository.findByBookingIdOrderById(booking.getId());
        var assignments = new java.util.LinkedHashMap<Long,Long>();
        for (var row : rows) if (row.getStaffId() != null) assignments.put(row.getStoreServiceId(), row.getStaffId());
        if (!assignments.isEmpty()) booking.setServiceStaff(assignments);
        List<Long> ids = rows.stream()
                .map(BookingServiceEntity::getStoreServiceId)
                .toList();
        if (ids.isEmpty() && booking.getServiceId() != null) {
            ids = List.of(booking.getServiceId());
        }
        booking.setServiceIds(ids);
        return booking;
    }

    private void saveServices(Long bookingId, List<Long> serviceIds) {
        saveServices(bookingId, serviceIds, java.util.Map.of());
    }

    private void saveServices(Long bookingId, List<Long> serviceIds, java.util.Map<Long, java.math.BigDecimal> staffPrices) {
        if (bookingId == null || serviceIds == null) {
            return;
        }
        for (Long serviceId : serviceIds) {
            BookingServiceEntity row = new BookingServiceEntity();
            row.setBookingId(bookingId);
            row.setStoreServiceId(serviceId);
            row.setStaffPrice(staffPrices.get(serviceId));
            bookingServiceRepository.save(row);
        }
    }

    private BookingDetailsDTO named(BookingDetails booking) {
        BookingDetailsDTO dto = bookingDetailsNameEnricher.enrich(BookingDetailsDTOMapper.toDTO(booking));
        if (dto != null && !biz.craftline.server.feature.ordermanagement.application.service.VisitLocations
                .customerSeesMeetingLink(dto.getBookingStatus())) {
            dto.setMeetingLink(null);
        }
        return dto;
    }

    private String customerName(CustomerEntity customer) {
        return Stream.of(customer.getFirstName(), customer.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" "));
    }

    private String employeeName(MembershipEntity membership) {
        if (membership.getProfile() != null && membership.getProfile().getName() != null
                && !membership.getProfile().getName().isBlank()) {
            return membership.getProfile().getName();
        }
        return "Employee " + membership.getId();
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Appointment date is required");
        }
        return LocalDate.parse(value.substring(0, 10));
    }

    private LocalTime parseTime(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Appointment time is required");
        }
        String trimmed = value.trim();
        return LocalTime.parse(trimmed.length() >= 5 ? trimmed.substring(0, 5) : trimmed);
    }

    private Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private LocalDate toLocalDate(Date value) {
        return value.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
