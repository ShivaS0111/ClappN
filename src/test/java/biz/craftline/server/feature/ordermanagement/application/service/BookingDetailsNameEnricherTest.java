package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.EmployeeProfileRepository;
import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.CustomerSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingDetailsNameEnricherTest {

    @Mock CustomerRepository customerRepository;
    @Mock ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    @Mock EmployeeProfileRepository employeeProfileRepository;
    @Mock CustomerSubscriptionRepository subscriptionRepository;
    @InjectMocks BookingDetailsNameEnricher enricher;

    @Test
    void fillsCustomerServiceAndStaffNames() {
        BookingDetailsDTO dto = BookingDetailsDTO.builder()
                .storeId(1L)
                .customerId(1L)
                .serviceId(7L)
                .staffId(3L)
                .build();
        CustomerEntity customer = new CustomerEntity();
        customer.setId(1L);
        customer.setFirstName("Ramu");
        StoreOfferedServiceEntity service = new StoreOfferedServiceEntity();
        service.setId(7L);
        service.setAliasName("Saree Pico");
        MembershipEntity membership = new MembershipEntity();
        membership.setId(3L);
        EmployeeProfileEntity staff = new EmployeeProfileEntity();
        staff.setMembership(membership);
        staff.setName("Praveena");

        when(customerRepository.findAllById(anyCollection())).thenReturn(List.of(customer));
        when(servicesOfferedByStoreRepository.findAllById(anyCollection())).thenReturn(List.of(service));
        when(employeeProfileRepository.findByMembership_IdIn(anyCollection())).thenReturn(List.of(staff));

        BookingDetailsDTO named = enricher.enrich(dto);

        assertEquals("Ramu", named.getCustomerName());
        assertEquals("Saree Pico", named.getServiceName());
        assertEquals("Praveena", named.getStaffName());
    }
}
