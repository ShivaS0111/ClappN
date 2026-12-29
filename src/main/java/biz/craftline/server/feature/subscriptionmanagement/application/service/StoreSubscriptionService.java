package biz.craftline.server.feature.subscriptionmanagement.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.domain.model.Customer;
import biz.craftline.server.feature.customermanagement.domain.service.CustomerService;
import biz.craftline.server.feature.invoicemanagement.domain.model.Invoice;
import biz.craftline.server.feature.invoicemanagement.domain.service.InvoiceDomainService;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.feature.paymentmanagement.domain.model.PaymentInfo;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CustomerSubscriptionDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SellSubscriptionRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SubscriptionPackageDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SubscriptionPackageServiceDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.SubscriptionPackageTermDTO;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntitlementEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionVisitEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageServiceEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageTermEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionEntitlementRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionVisitRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageTermRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StoreSubscriptionService {
    public static final long ORDER_TYPE_SUBSCRIPTION = 5L;
    private static final Set<Integer> ALLOWED_TERMS = Set.of(1, 3, 6, 12);

    private final StoreSubscriptionPackageRepository packageRepository;
    private final StoreSubscriptionPackageTermRepository termRepository;
    private final CustomerSubscriptionRepository subscriptionRepository;
    private final CustomerSubscriptionSeatRepository seatRepository;
    private final CustomerSubscriptionEntitlementRepository entitlementRepository;
    private final CustomerSubscriptionVisitRepository visitRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final CustomerService customerService;
    private final OrderService orderService;
    private final InvoiceDomainService invoiceDomainService;
    private final SecurityContextService securityContextService;
    private final CapabilityEngine capabilities;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<SubscriptionPackageDTO> listPackages(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return packageRepository.findByStoreIdOrderByIdDesc(storeId).stream().map(this::toPackageDto).toList();
    }

    @Transactional(readOnly = true)
    public SubscriptionPackageDTO getPackage(Long id) {
        StoreSubscriptionPackageEntity pkg = requirePackage(id);
        securityContextService.validateStoreAccess(pkg.getStoreId());
        return toPackageDto(pkg);
    }

    @Transactional
    public SubscriptionPackageDTO savePackage(SubscriptionPackageDTO dto) {
        if (dto.getStoreId() == null) {
            throw new IllegalArgumentException("storeId is required");
        }
        securityContextService.validateStoreAccess(dto.getStoreId());
        securityContextService.requireOperationalStore(dto.getStoreId());
        capabilities.require(dto.getStoreId(), Capability.SUBSCRIPTIONS);
        validatePackage(dto);

        StoreSubscriptionPackageEntity entity = dto.getId() == null
                ? new StoreSubscriptionPackageEntity()
                : requirePackage(dto.getId());
        if (entity.getId() != null && !Objects.equals(entity.getStoreId(), dto.getStoreId())) {
            throw new IllegalArgumentException("Package store cannot change");
        }
        boolean termsChanged = entity.getId() == null
                || !Objects.equals(entity.getTermsText(), dto.getTermsText().trim());
        entity.setStoreId(dto.getStoreId());
        entity.setName(dto.getName().trim());
        entity.setDescription(dto.getDescription());
        if (dto.getSearchNames() != null || entity.getId() == null) {
            entity.setSearchNames(biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.clean(
                    dto.getSearchNames() == null ? java.util.List.of() : dto.getSearchNames()));
        }
        entity.setSeatCount(dto.getSeatCount());
        entity.setTermsText(dto.getTermsText().trim());
        entity.setTermsVersion(entity.getTermsVersion() == null ? 1 : entity.getTermsVersion() + (termsChanged && entity.getId() != null ? 1 : 0));
        entity.setActive(dto.getActive() == null || dto.getActive());
        entity.getServices().clear();
        entity.getTerms().clear();
        StoreSubscriptionPackageEntity saved = packageRepository.save(entity);

        for (SubscriptionPackageServiceDTO serviceDto : dto.getServices()) {
            StoreSubscriptionPackageServiceEntity row = new StoreSubscriptionPackageServiceEntity();
            row.setPkg(saved);
            row.setStoreServiceId(serviceDto.getStoreServiceId());
            boolean unlimited = Boolean.TRUE.equals(serviceDto.getUnlimited());
            row.setUnlimited(unlimited);
            row.setVisitQuota(unlimited ? null : serviceDto.getVisitQuota());
            saved.getServices().add(row);
        }
        for (SubscriptionPackageTermDTO termDto : dto.getTerms()) {
            StoreSubscriptionPackageTermEntity row = new StoreSubscriptionPackageTermEntity();
            row.setPkg(saved);
            row.setTermMonths(termDto.getTermMonths());
            row.setPrice(termDto.getPrice());
            saved.getTerms().add(row);
        }
        return toPackageDto(packageRepository.save(saved));
    }

    @Transactional
    public SubscriptionPackageDTO setPackageActive(Long id, boolean active) {
        StoreSubscriptionPackageEntity pkg = requirePackage(id);
        securityContextService.validateStoreAccess(pkg.getStoreId());
        securityContextService.requireOperationalStore(pkg.getStoreId());
        capabilities.require(pkg.getStoreId(), Capability.SUBSCRIPTIONS);
        pkg.setActive(active);
        return toPackageDto(packageRepository.save(pkg));
    }

    @Transactional
    public List<CustomerSubscriptionDTO> listSold(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        expireEnded(storeId);
        return subscriptionRepository.findByStoreIdOrderByIdDesc(storeId).stream().map(this::toSoldDto).toList();
    }

    @Transactional
    public CustomerSubscriptionDTO getSold(Long id) {
        CustomerSubscriptionEntity sold = requireSold(id);
        securityContextService.validateStoreAccess(sold.getStoreId());
        expireIfNeeded(sold);
        return toSoldDto(sold);
    }

    @Transactional
    public CustomerSubscriptionDTO sell(SellSubscriptionRequest request) {
        if (request.getStoreId() == null || request.getPackageId() == null || request.getTermMonths() == null
                || request.getBuyerCustomerId() == null) {
            throw new IllegalArgumentException("storeId, packageId, termMonths and buyerCustomerId are required");
        }
        if (!Boolean.TRUE.equals(request.getAcceptedTerms())) {
            throw new IllegalArgumentException("Terms and conditions must be accepted");
        }
        if (request.getCashReceivedMinor() == null || request.getCashReceivedMinor() < 0) {
            throw new IllegalArgumentException("Cash received is required");
        }
        securityContextService.validateStoreAccess(request.getStoreId());
        securityContextService.requireOperationalStore(request.getStoreId());
        capabilities.require(request.getStoreId(), Capability.SUBSCRIPTIONS);

        StoreSubscriptionPackageEntity pkg = requirePackage(request.getPackageId());
        if (!Objects.equals(pkg.getStoreId(), request.getStoreId()) || !Boolean.TRUE.equals(pkg.getActive())) {
            throw new IllegalArgumentException("Subscription package is not available at this store");
        }
        StoreSubscriptionPackageTermEntity term = termRepository
                .findByPkg_IdAndTermMonths(pkg.getId(), request.getTermMonths())
                .orElseThrow(() -> new IllegalArgumentException("Term is not offered on this package"));
        requireStoreCustomer(request.getStoreId(), request.getBuyerCustomerId());

        List<Long> extraSeats = request.getSeatCustomerIds() == null ? List.of() : request.getSeatCustomerIds();
        LinkedHashSet<Long> seatCustomers = new LinkedHashSet<>();
        seatCustomers.add(request.getBuyerCustomerId());
        for (Long customerId : extraSeats) {
            if (customerId != null) {
                requireStoreCustomer(request.getStoreId(), customerId);
                seatCustomers.add(customerId);
            }
        }
        if (seatCustomers.size() > pkg.getSeatCount()) {
            throw new IllegalArgumentException("Seat count exceeds the package");
        }

        Order order = new Order();
        order.setStoreId(request.getStoreId());
        order.setCustomerId(request.getBuyerCustomerId());
        PaymentInfo payment = new PaymentInfo();
        payment.setPaymentMethod("CASH");
        order.setPaymentInfo(payment);
        OrderItem item = new OrderItem();
        item.setItemType(ORDER_TYPE_SUBSCRIPTION);
        item.setItemIId(pkg.getId());
        item.setQuantity(1);
        item.setTermMonths(term.getTermMonths());
        item.setItemName(pkg.getName() + " · " + term.getTermMonths() + " month"
                + (term.getTermMonths() == 1 ? "" : "s"));
        order.setItems(List.of(item));

        Order placed = orderService.placeOrder(order);
        orderService.recordCashReceipt(placed.getId(), request.getCashReceivedMinor());
        orderService.completeOrder(placed.getId());
        Invoice invoice = invoiceDomainService.generate(placed.getId(), request.getStoreId());

        LocalDate start = LocalDate.now();
        if (request.getPreviousSubscriptionId() != null) {
            CustomerSubscriptionEntity previous = requireSold(request.getPreviousSubscriptionId());
            if (!Objects.equals(previous.getStoreId(), request.getStoreId())
                    || !Objects.equals(previous.getPackageId(), pkg.getId())) {
                throw new IllegalArgumentException("Renewal must use the same store package");
            }
            expireIfNeeded(previous);
            if (previous.getEndDate() != null && !previous.getEndDate().isBefore(start)) {
                start = previous.getEndDate().plusDays(1);
            }
            previous.setStatus("RENEWED");
            subscriptionRepository.save(previous);
        }

        CustomerSubscriptionEntity sold = new CustomerSubscriptionEntity();
        sold.setStoreId(request.getStoreId());
        sold.setPackageId(pkg.getId());
        sold.setBuyerCustomerId(request.getBuyerCustomerId());
        sold.setOrderId(placed.getId());
        sold.setInvoiceId(invoice.getId());
        sold.setPreviousSubscriptionId(request.getPreviousSubscriptionId());
        sold.setStatus("ACTIVE");
        sold.setTermMonths(term.getTermMonths());
        sold.setStartDate(start);
        sold.setEndDate(start.plusMonths(term.getTermMonths()).minusDays(1));
        sold.setTermsVersion(pkg.getTermsVersion());
        sold.setAcceptedTerms(pkg.getTermsText());
        sold.setSeatCount(pkg.getSeatCount());
        CustomerSubscriptionEntity saved = subscriptionRepository.save(sold);

        int seatNumber = 1;
        for (Long customerId : seatCustomers) {
            CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
            seat.setSubscription(saved);
            seat.setCustomerId(customerId);
            seat.setSeatNumber(seatNumber++);
            seat.setBuyerSeat(Objects.equals(customerId, request.getBuyerCustomerId()));
            saved.getSeats().add(seat);
        }
        for (StoreSubscriptionPackageServiceEntity service : pkg.getServices()) {
            CustomerSubscriptionEntitlementEntity entitlement = new CustomerSubscriptionEntitlementEntity();
            entitlement.setSubscription(saved);
            entitlement.setStoreServiceId(service.getStoreServiceId());
            entitlement.setUnlimited(Boolean.TRUE.equals(service.getUnlimited()));
            entitlement.setVisitQuota(service.getVisitQuota());
            entitlement.setRemainingVisits(Boolean.TRUE.equals(service.getUnlimited()) ? null : service.getVisitQuota());
            saved.getEntitlements().add(entitlement);
        }
        return toSoldDto(subscriptionRepository.save(saved));
    }

    @Transactional
    public CustomerSubscriptionDTO assignSeat(Long subscriptionId, Long seatId, Long customerId) {
        CustomerSubscriptionEntity sold = requireSold(subscriptionId);
        securityContextService.validateStoreAccess(sold.getStoreId());
        securityContextService.requireOperationalStore(sold.getStoreId());
        capabilities.require(sold.getStoreId(), Capability.SUBSCRIPTIONS);
        expireIfNeeded(sold);
        if (!"ACTIVE".equals(sold.getStatus())) {
            throw new IllegalArgumentException("Seats can be assigned only on an active subscription");
        }
        requireStoreCustomer(sold.getStoreId(), customerId);
        CustomerSubscriptionSeatEntity seat = seatRepository.findByIdAndSubscription_Id(seatId, subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Seat not found"));
        if (Boolean.TRUE.equals(seat.getBuyerSeat())) {
            throw new IllegalArgumentException("Buyer seat stays with the buyer");
        }
        seat.setCustomerId(customerId);
        seatRepository.save(seat);
        return toSoldDto(sold);
    }

    @Transactional
    public CustomerSubscriptionDTO addSeat(Long subscriptionId, Long customerId) {
        CustomerSubscriptionEntity sold = requireSold(subscriptionId);
        securityContextService.validateStoreAccess(sold.getStoreId());
        securityContextService.requireOperationalStore(sold.getStoreId());
        capabilities.require(sold.getStoreId(), Capability.SUBSCRIPTIONS);
        expireIfNeeded(sold);
        if (!"ACTIVE".equals(sold.getStatus())) {
            throw new IllegalArgumentException("Seats can be added only on an active subscription");
        }
        requireStoreCustomer(sold.getStoreId(), customerId);
        List<CustomerSubscriptionSeatEntity> seats = seatRepository.findBySubscription_IdOrderBySeatNumberAsc(subscriptionId);
        if (seats.size() >= sold.getSeatCount()) {
            throw new IllegalArgumentException("All seats are already filled");
        }
        boolean already = seats.stream().anyMatch(seat -> Objects.equals(seat.getCustomerId(), customerId));
        if (already) {
            throw new IllegalArgumentException("Customer already has a seat");
        }
        CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
        seat.setSubscription(sold);
        seat.setCustomerId(customerId);
        seat.setSeatNumber(seats.size() + 1);
        seat.setBuyerSeat(false);
        seatRepository.save(seat);
        return toSoldDto(requireSold(subscriptionId));
    }

    public StoreSubscriptionPackageEntity requireSellablePackage(Long storeId, Long packageId, Integer termMonths) {
        StoreSubscriptionPackageEntity pkg = packageRepository.findById(packageId).orElse(null);
        if (pkg == null || !Objects.equals(pkg.getStoreId(), storeId) || !Boolean.TRUE.equals(pkg.getActive())) {
            return null;
        }
        if (termMonths == null || termRepository.findByPkg_IdAndTermMonths(packageId, termMonths).isEmpty()) {
            return null;
        }
        return pkg;
    }

    public Double resolveTermPrice(Long packageId, Integer termMonths) {
        return termRepository.findByPkg_IdAndTermMonths(packageId, termMonths)
                .map(StoreSubscriptionPackageTermEntity::getPrice)
                .orElse(null);
    }

    private void validatePackage(SubscriptionPackageDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new IllegalArgumentException("Package name is required");
        }
        if (dto.getSeatCount() == null || dto.getSeatCount() < 1) {
            throw new IllegalArgumentException("Seat count must be at least 1");
        }
        if (dto.getTermsText() == null || dto.getTermsText().isBlank()) {
            throw new IllegalArgumentException("Terms and conditions are required");
        }
        if (dto.getServices() == null || dto.getServices().isEmpty()) {
            throw new IllegalArgumentException("Add at least one service");
        }
        if (dto.getTerms() == null || dto.getTerms().isEmpty()) {
            throw new IllegalArgumentException("Add at least one term price");
        }
        Set<Long> serviceIds = new LinkedHashSet<>();
        for (SubscriptionPackageServiceDTO service : dto.getServices()) {
            if (service.getStoreServiceId() == null || !serviceIds.add(service.getStoreServiceId())) {
                throw new IllegalArgumentException("Each included service must be unique");
            }
            StoreOfferedServiceEntity offering = servicesOfferedByStoreRepository.findById(service.getStoreServiceId())
                    .orElseThrow(() -> new IllegalArgumentException("Service is not offered by this store"));
            if (!Objects.equals(offering.getStoreId(), dto.getStoreId())) {
                throw new IllegalArgumentException("Service is not offered by this store");
            }
            boolean unlimited = Boolean.TRUE.equals(service.getUnlimited());
            if (!unlimited && (service.getVisitQuota() == null || service.getVisitQuota() < 1)) {
                throw new IllegalArgumentException("Quota services need a visit count of at least 1");
            }
        }
        Set<Integer> terms = new LinkedHashSet<>();
        for (SubscriptionPackageTermDTO term : dto.getTerms()) {
            if (term.getTermMonths() == null || !ALLOWED_TERMS.contains(term.getTermMonths()) || !terms.add(term.getTermMonths())) {
                throw new IllegalArgumentException("Terms must be unique values of 1, 3, 6 or 12 months");
            }
            if (term.getPrice() == null || term.getPrice() < 0) {
                throw new IllegalArgumentException("Each term needs a price");
            }
        }
    }

    private void requireStoreCustomer(Long storeId, Long customerId) {
        Customer customer = customerService.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
        if (customer.getStoreId() != null && !Objects.equals(customer.getStoreId(), storeId)) {
            throw new IllegalArgumentException("Customer is outside this store");
        }
        if (customer.getStatus() != 1 && customer.getStatus() != 2) {
            throw new IllegalArgumentException("Customer must be active");
        }
    }

    private StoreSubscriptionPackageEntity requirePackage(Long id) {
        return packageRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Subscription package not found"));
    }

    private CustomerSubscriptionEntity requireSold(Long id) {
        return subscriptionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Subscription not found"));
    }

    private void expireEnded(Long storeId) {
        for (CustomerSubscriptionEntity sold : subscriptionRepository.findByStoreIdOrderByIdDesc(storeId)) {
            expireIfNeeded(sold);
        }
    }

    private void expireIfNeeded(CustomerSubscriptionEntity sold) {
        if ("ACTIVE".equals(sold.getStatus()) && sold.getEndDate() != null && sold.getEndDate().isBefore(LocalDate.now())) {
            sold.setStatus("EXPIRED");
            subscriptionRepository.save(sold);
        }
    }

    private SubscriptionPackageDTO toPackageDto(StoreSubscriptionPackageEntity entity) {
        SubscriptionPackageDTO dto = new SubscriptionPackageDTO();
        dto.setId(entity.getId());
        dto.setStoreId(entity.getStoreId());
        dto.setName(entity.getName());
        dto.setDescription(entity.getDescription());
        dto.setSearchNames(entity.getSearchNames());
        dto.setSeatCount(entity.getSeatCount());
        dto.setTermsText(entity.getTermsText());
        dto.setTermsVersion(entity.getTermsVersion());
        dto.setActive(entity.getActive());
        List<SubscriptionPackageServiceDTO> services = new ArrayList<>();
        if (entity.getServices() != null) {
            for (StoreSubscriptionPackageServiceEntity row : entity.getServices()) {
                SubscriptionPackageServiceDTO serviceDto = new SubscriptionPackageServiceDTO();
                serviceDto.setStoreServiceId(row.getStoreServiceId());
                serviceDto.setUnlimited(row.getUnlimited());
                serviceDto.setVisitQuota(row.getVisitQuota());
                servicesOfferedByStoreRepository.findById(row.getStoreServiceId())
                        .ifPresent(offering -> serviceDto.setServiceName(offering.getAliasName()));
                services.add(serviceDto);
            }
        }
        dto.setServices(services);
        List<SubscriptionPackageTermDTO> terms = new ArrayList<>();
        if (entity.getTerms() != null) {
            for (StoreSubscriptionPackageTermEntity row : entity.getTerms()) {
                SubscriptionPackageTermDTO termDto = new SubscriptionPackageTermDTO();
                termDto.setTermMonths(row.getTermMonths());
                termDto.setPrice(row.getPrice());
                terms.add(termDto);
            }
        }
        dto.setTerms(terms);
        return dto;
    }

    private CustomerSubscriptionDTO toSoldDto(CustomerSubscriptionEntity entity) {
        CustomerSubscriptionDTO dto = new CustomerSubscriptionDTO();
        dto.setId(entity.getId());
        dto.setStoreId(entity.getStoreId());
        dto.setPackageId(entity.getPackageId());
        packageRepository.findById(entity.getPackageId()).ifPresent(pkg -> dto.setPackageName(pkg.getName()));
        dto.setBuyerCustomerId(entity.getBuyerCustomerId());
        dto.setOrderId(entity.getOrderId());
        dto.setInvoiceId(entity.getInvoiceId());
        dto.setPreviousSubscriptionId(entity.getPreviousSubscriptionId());
        dto.setStatus(entity.getStatus());
        dto.setTermMonths(entity.getTermMonths());
        dto.setStartDate(entity.getStartDate());
        dto.setEndDate(entity.getEndDate());
        dto.setTermsVersion(entity.getTermsVersion());
        dto.setAcceptedTerms(entity.getAcceptedTerms());
        dto.setSeatCount(entity.getSeatCount());
        List<CustomerSubscriptionDTO.SeatDTO> seats = new ArrayList<>();
        for (CustomerSubscriptionSeatEntity seat : seatRepository.findBySubscription_IdOrderBySeatNumberAsc(entity.getId())) {
            CustomerSubscriptionDTO.SeatDTO seatDto = new CustomerSubscriptionDTO.SeatDTO();
            seatDto.setId(seat.getId());
            seatDto.setCustomerId(seat.getCustomerId());
            seatDto.setSeatNumber(seat.getSeatNumber());
            seatDto.setBuyerSeat(seat.getBuyerSeat());
            seatDto.setUserId(seat.getUserId());
            if (seat.getUserId() != null) {
                userRepository.findById(seat.getUserId()).ifPresent(user -> seatDto.setLoginEmail(user.getEmail()));
            }
            seats.add(seatDto);
        }
        dto.setSeats(seats);
        List<CustomerSubscriptionDTO.EntitlementDTO> entitlements = new ArrayList<>();
        for (CustomerSubscriptionEntitlementEntity row : entitlementRepository.findBySubscription_Id(entity.getId())) {
            CustomerSubscriptionDTO.EntitlementDTO entitlementDto = new CustomerSubscriptionDTO.EntitlementDTO();
            entitlementDto.setStoreServiceId(row.getStoreServiceId());
            entitlementDto.setUnlimited(row.getUnlimited());
            entitlementDto.setVisitQuota(row.getVisitQuota());
            entitlementDto.setRemainingVisits(row.getRemainingVisits());
            entitlementDto.setReservedVisits(visitRepository
                    .findBySubscriptionIdAndStoreServiceIdAndStatus(entity.getId(), row.getStoreServiceId(), "RESERVED")
                    .size());
            entitlements.add(entitlementDto);
        }
        dto.setEntitlements(entitlements);
        return dto;
    }
}
