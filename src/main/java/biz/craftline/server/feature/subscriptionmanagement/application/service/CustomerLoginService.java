package biz.craftline.server.feature.subscriptionmanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CreateCustomerLoginRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CustomerLoginDTO;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.StoreCustomerSettingsDTO;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RoleRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CustomerLoginService {
    private final CustomerSubscriptionRepository subscriptionRepository;
    private final CustomerSubscriptionSeatRepository seatRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StoreRepository storeRepository;
    private final SecurityContextService securityContextService;

    @Transactional
    public CustomerLoginDTO createLogin(Long subscriptionId, Long seatId, CreateCustomerLoginRequest request) {
        CustomerSubscriptionEntity sold = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription not found"));
        securityContextService.validateStoreAccess(sold.getStoreId());
        securityContextService.requireOperationalStore(sold.getStoreId());
        CustomerSubscriptionSeatEntity seat = seatRepository.findByIdAndSubscription_Id(seatId, subscriptionId)
                .orElseThrow(() -> new IllegalArgumentException("Seat not found"));
        CustomerEntity customer = customerRepository.findById(seat.getCustomerId())
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
        if (customer.getUserId() != null) {
            UserEntity existing = userRepository.findById(customer.getUserId())
                    .orElseThrow(() -> new IllegalArgumentException("Customer login is missing"));
            linkCustomer(customer, existing.getId());
            return toDto(existing, customer.getId(), seat.getId());
        }
        if (request == null || request.getEmail() == null || request.getEmail().isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        UserEntity user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            if (request.getPassword() == null || request.getPassword().length() < 8) {
                throw new IllegalArgumentException("Password must be at least 8 characters");
            }
            user = createCustomerUser(customer, email, request.getPassword());
        } else {
            boolean customerOnly = user.getRoles().stream().allMatch(role -> "CUSTOMER".equals(role.getName()));
            if (!customerOnly) {
                throw new IllegalArgumentException("This email already has a staff login");
            }
            boolean linkedElsewhere = customerRepository.findByUserId(user.getId()).stream()
                    .anyMatch(other -> !Objects.equals(other.getId(), customer.getId()));
            if (linkedElsewhere) {
                throw new IllegalArgumentException("This email is already linked to another customer");
            }
        }
        linkCustomer(customer, user.getId());
        return toDto(user, customer.getId(), seat.getId());
    }

    @Transactional(readOnly = true)
    public StoreCustomerSettingsDTO getSettings(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return toSettings(requireStore(storeId));
    }

    @Transactional
    public StoreCustomerSettingsDTO saveSettings(Long storeId, StoreCustomerSettingsDTO request) {
        securityContextService.validateStoreAccess(storeId);
        securityContextService.requireOperationalStore(storeId);
        StoreEntity store = requireStore(storeId);
        if (request != null && request.getCustomerMayChooseEmployee() != null) {
            store.setCustomerMayChooseEmployee(request.getCustomerMayChooseEmployee());
        }
        if (request != null && request.getCustomerCancelHours() != null) {
            if (request.getCustomerCancelHours() < 0) {
                throw new IllegalArgumentException("Cancel hours cannot be negative");
            }
            store.setCustomerCancelHours(request.getCustomerCancelHours());
        }
        return toSettings(storeRepository.save(store));
    }

    private UserEntity createCustomerUser(CustomerEntity customer, String email, String password) {
        RoleEntity role = roleRepository.findByName("CUSTOMER")
                .orElseThrow(() -> new IllegalArgumentException("CUSTOMER role is not seeded"));
        UserEntity user = new UserEntity();
        user.setFullName(customerName(customer));
        user.setEmail(email);
        user.setPassword(new BCryptPasswordEncoder().encode(password));
        user.setEnabled(true);
        user.setVerified(1);
        user.setAccountNonLocked(true);
        user.setAccountNonExpired(true);
        user.setCredentialsNonExpired(true);
        user.getRoles().add(role);
        return userRepository.save(user);
    }

    private void linkCustomer(CustomerEntity customer, Long userId) {
        customer.setUserId(userId);
        customerRepository.save(customer);
        for (CustomerSubscriptionSeatEntity seat : seatRepository.findByCustomerId(customer.getId())) {
            seat.setUserId(userId);
            seatRepository.save(seat);
        }
    }

    private StoreEntity requireStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found"));
    }

    private StoreCustomerSettingsDTO toSettings(StoreEntity store) {
        StoreCustomerSettingsDTO dto = new StoreCustomerSettingsDTO();
        dto.setStoreId(store.getId());
        dto.setCustomerMayChooseEmployee(Boolean.TRUE.equals(store.getCustomerMayChooseEmployee()));
        dto.setCustomerCancelHours(store.getCustomerCancelHours() == null ? 2 : store.getCustomerCancelHours());
        return dto;
    }

    private CustomerLoginDTO toDto(UserEntity user, Long customerId, Long seatId) {
        CustomerLoginDTO dto = new CustomerLoginDTO();
        dto.setUserId(user.getId());
        dto.setCustomerId(customerId);
        dto.setSeatId(seatId);
        dto.setEmail(user.getEmail());
        return dto;
    }

    private String customerName(CustomerEntity customer) {
        String name = Stream.of(customer.getFirstName(), customer.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(" "));
        return name.isBlank() ? "Customer" : name;
    }
}
