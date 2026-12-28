package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileEntity;
import biz.craftline.server.feature.membership.infra.repository.EmployeeProfileRepository;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class BookingDetailsNameEnricher {
    private final CustomerRepository customerRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final EmployeeProfileRepository employeeProfileRepository;
    private final CustomerSubscriptionRepository subscriptionRepository;

    public BookingDetailsDTO enrich(BookingDetailsDTO dto) {
        if (dto == null) {
            return null;
        }
        enrichAll(List.of(dto));
        return dto;
    }

    public List<BookingDetailsDTO> enrichAll(List<BookingDetailsDTO> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return dtos;
        }
        Map<Long, String> customers = customerRepository.findAllById(ids(dtos.stream().map(BookingDetailsDTO::getCustomerId)))
                .stream()
                .collect(Collectors.toMap(CustomerEntity::getId, this::customerName));
        Map<Long, String> staff = employeeProfileRepository.findByMembership_IdIn(ids(dtos.stream().flatMap(dto ->
                dto.getServiceStaff() == null ? java.util.stream.Stream.of(dto.getStaffId()) : dto.getServiceStaff().values().stream())))
                .stream()
                .filter(profile -> profile.getMembership() != null && profile.getMembership().getId() != null)
                .collect(Collectors.toMap(profile -> profile.getMembership().getId(), this::staffName, (left, right) -> left));
        Map<Long, StoreOfferedServiceEntity> offerings = new HashMap<>();
        servicesOfferedByStoreRepository.findAllById(ids(dtos.stream().flatMap(dto -> serviceIds(dto).stream())))
                .forEach(offering -> offerings.put(offering.getId(), offering));
        Map<Long, Long> subscriptionInvoices = subscriptionRepository.findAllById(ids(dtos.stream()
                        .filter(dto -> dto.getInvoiceId() == null && biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.closesBookingWork(dto.getBookingStatus()))
                        .map(BookingDetailsDTO::getSubscriptionId)))
                .stream()
                .filter(subscription -> subscription.getInvoiceId() != null)
                .collect(Collectors.toMap(CustomerSubscriptionEntity::getId, CustomerSubscriptionEntity::getInvoiceId));

        for (BookingDetailsDTO dto : dtos) {
            if (dto.getCustomerId() != null) {
                dto.setCustomerName(customers.get(dto.getCustomerId()));
            }
            if (dto.getStaffId() != null) {
                dto.setStaffName(staff.get(dto.getStaffId()));
            }
            if (dto.getServiceStaff() != null && !dto.getServiceStaff().isEmpty()) {
                dto.setStaffName(dto.getServiceStaff().entrySet().stream().map(entry -> {
                    var service = offerings.get(entry.getKey());
                    String label = service == null ? "Service" : service.getAliasName();
                    return label + " · " + staff.getOrDefault(entry.getValue(), "Staff #" + entry.getValue());
                }).collect(Collectors.joining(", ")));
            }
            dto.setServiceName(serviceName(dto, offerings));
            if (dto.getInvoiceId() == null && biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.closesBookingWork(dto.getBookingStatus())
                    && dto.getSubscriptionId() != null) {
                dto.setInvoiceId(subscriptionInvoices.get(dto.getSubscriptionId()));
            }
        }
        return dtos;
    }

    private String serviceName(BookingDetailsDTO dto, Map<Long, StoreOfferedServiceEntity> offerings) {
        List<String> names = new java.util.ArrayList<>();
        for (Long serviceId : serviceIds(dto)) {
            StoreOfferedServiceEntity offering = offerings.get(serviceId);
            if (offering == null && dto.getStoreId() != null) {
                offering = servicesOfferedByStoreRepository
                        .findByStoreIdAndBusinessServiceId(dto.getStoreId(), serviceId)
                        .orElse(null);
            }
            if (offering != null && offering.getAliasName() != null && !offering.getAliasName().isBlank()) {
                names.add(offering.getAliasName());
            }
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }

    private List<Long> serviceIds(BookingDetailsDTO dto) {
        if (dto.getServiceIds() != null && !dto.getServiceIds().isEmpty()) {
            return dto.getServiceIds();
        }
        return dto.getServiceId() == null ? List.of() : List.of(dto.getServiceId());
    }

    private String customerName(CustomerEntity customer) {
        return Stream.of(customer.getFirstName(), customer.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" "));
    }

    private String staffName(EmployeeProfileEntity profile) {
        if (profile.getName() != null && !profile.getName().isBlank()) {
            return profile.getName();
        }
        return Stream.of(profile.getFirstName(), profile.getLastName(), profile.getSurName())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" "));
    }

    private List<Long> ids(Stream<Long> values) {
        return values.filter(Objects::nonNull).distinct().toList();
    }
}
