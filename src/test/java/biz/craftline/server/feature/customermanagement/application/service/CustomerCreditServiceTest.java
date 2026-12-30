package biz.craftline.server.feature.customermanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.capability.Capability;
import biz.craftline.server.feature.capability.CapabilityEngine;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerCreditEntryEntity;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerCreditEntryRepository;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerCreditServiceTest {
    @Mock private CustomerRepository customers;
    @Mock private CustomerCreditEntryRepository entries;
    @Mock private SecurityContextService security;
    @Mock private CapabilityEngine capabilities;
    @Mock private CapabilityEngine.Policy policy;
    @InjectMocks private CustomerCreditService credit;

    private CustomerEntity customer;

    @BeforeEach
    void setUp() {
        customer = CustomerEntity.builder().id(7L).storeId(1L).firstName("Asha").creditBalance(BigDecimal.ZERO).build();
        lenient().when(capabilities.store(1L)).thenReturn(policy);
        lenient().when(policy.enabled(Capability.CREDIT)).thenReturn(true);
        lenient().doNothing().when(policy).require(Capability.CREDIT);
        lenient().when(security.getCurrentUserId()).thenReturn(3L);
    }

    @Test
    void recordsSaleAndPartialRepayment() {
        OrderEntity order = new OrderEntity();
        order.setId(11L);
        order.setStoreId(1L);
        order.setCustomerId(7L);
        order.setTotalAmount(new BigDecimal("40.00"));
        when(customers.findById(7L)).thenReturn(Optional.of(customer));
        when(customers.findByIdForUpdate(7L)).thenReturn(Optional.of(customer));
        when(entries.findFirstByOrderIdAndEntryTypeOrderByIdDesc(11L, CustomerCreditService.SALE)).thenReturn(Optional.empty());
        when(entries.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        credit.recordSale(order);
        assertEquals(new BigDecimal("40.00"), customer.getCreditBalance());

        when(entries.findByCustomerIdOrderByIdDesc(7L)).thenReturn(java.util.List.of());
        var after = credit.repay(7L, 1500L);
        assertEquals(25.00, after.creditBalance());
        ArgumentCaptor<CustomerCreditEntryEntity> written = ArgumentCaptor.forClass(CustomerCreditEntryEntity.class);
        verify(entries, times(2)).save(written.capture());
        assertEquals(CustomerCreditService.REPAYMENT, written.getAllValues().get(1).getEntryType());
    }

    @Test
    void rejectsGuestCreditAndOverRepayment() {
        assertThrows(IllegalArgumentException.class, () -> credit.requireSale(1L, null));
        customer.setCreditBalance(new BigDecimal("10.00"));
        when(customers.findByIdForUpdate(7L)).thenReturn(Optional.of(customer));
        assertThrows(IllegalArgumentException.class, () -> credit.repay(7L, 1500L));
    }

    @Test
    void disabledStoreCannotSellOnCredit() {
        doThrow(new AccessDeniedException("Customer credit disabled for this store")).when(capabilities).require(1L, Capability.CREDIT);
        assertThrows(AccessDeniedException.class, () -> credit.requireSale(1L, 7L));
    }
}
