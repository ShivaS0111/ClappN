package biz.craftline.server.feature.subscriptionmanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CreateCustomerLoginRequest;
import biz.craftline.server.feature.subscriptionmanagement.api.dto.CustomerLoginDTO;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.CustomerSubscriptionSeatEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionSeatRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RoleRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerLoginServiceTest {

    @Mock CustomerSubscriptionRepository subscriptionRepository;
    @Mock CustomerSubscriptionSeatRepository seatRepository;
    @Mock CustomerRepository customerRepository;
    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock StoreRepository storeRepository;
    @Mock SecurityContextService securityContextService;
    @InjectMocks CustomerLoginService service;

    @Test
    void createsCustomerLoginAndLinksSeat() {
        CustomerSubscriptionEntity sold = new CustomerSubscriptionEntity();
        sold.setId(2L);
        sold.setStoreId(1L);
        CustomerSubscriptionSeatEntity seat = new CustomerSubscriptionSeatEntity();
        seat.setId(4L);
        seat.setCustomerId(1L);
        seat.setSubscription(sold);
        CustomerEntity customer = new CustomerEntity();
        customer.setId(1L);
        customer.setFirstName("Ramu");
        RoleEntity role = new RoleEntity();
        role.setName("CUSTOMER");
        UserEntity saved = new UserEntity();
        saved.setId(50L);
        saved.setEmail("ramu@clapp.local");

        when(subscriptionRepository.findById(2L)).thenReturn(Optional.of(sold));
        when(seatRepository.findByIdAndSubscription_Id(4L, 2L)).thenReturn(Optional.of(seat));
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(userRepository.findByEmail("ramu@clapp.local")).thenReturn(Optional.empty());
        when(roleRepository.findByName("CUSTOMER")).thenReturn(Optional.of(role));
        when(userRepository.save(any(UserEntity.class))).thenReturn(saved);
        when(seatRepository.findByCustomerId(1L)).thenReturn(List.of(seat));

        CreateCustomerLoginRequest request = new CreateCustomerLoginRequest();
        request.setEmail("ramu@clapp.local");
        request.setPassword("password1");

        CustomerLoginDTO dto = service.createLogin(2L, 4L, request);

        assertEquals(50L, dto.getUserId());
        assertEquals("ramu@clapp.local", dto.getEmail());
        assertEquals(50L, customer.getUserId());
        assertEquals(50L, seat.getUserId());
        verify(securityContextService).validateStoreAccess(1L);
    }
}
