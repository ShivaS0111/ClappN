package biz.craftline.server.feature.customermanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.capability.Capability;
import biz.craftline.server.feature.capability.CapabilityEngine;
import biz.craftline.server.feature.customermanagement.api.dto.CustomerCreditDTO;
import biz.craftline.server.feature.customermanagement.api.dto.CustomerCreditEntryDTO;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerCreditEntryEntity;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerCreditEntryRepository;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CustomerCreditService {
    public static final String SALE = "SALE";
    public static final String REPAYMENT = "REPAYMENT";
    public static final String REVERSAL = "REVERSAL";

    private final CustomerRepository customers;
    private final CustomerCreditEntryRepository entries;
    private final SecurityContextService security;
    private final CapabilityEngine capabilities;

    public boolean enabled(Long storeId) {
        return capabilities.store(storeId).enabled(Capability.CREDIT);
    }

    public void requireSale(Long storeId, Long customerId) {
        capabilities.require(storeId, Capability.CREDIT);
        if (customerId == null) {
            throw new IllegalArgumentException("Credit sales need a saved customer");
        }
        CustomerEntity customer = customers.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));
        requireCustomerAccess(customer);
        if (customer.getStoreId() != null && !customer.getStoreId().equals(storeId)
                && customer.getBusinessId() == null) {
            throw new IllegalArgumentException("Credit sales need a customer of this store");
        }
    }

    @Transactional
    public void recordSale(OrderEntity order) {
        Long customerId = order.getCustomerId();
        requireSale(order.getStoreId(), customerId);
        BigDecimal amount = payable(order);
        if (entries.findFirstByOrderIdAndEntryTypeOrderByIdDesc(order.getId(), SALE).isPresent()
                && entries.findFirstByOrderIdAndEntryTypeOrderByIdDesc(order.getId(), REVERSAL).isEmpty()) {
            return;
        }
        CustomerEntity customer = lock(customerId);
        BigDecimal balance = customer.getCreditBalance().add(amount);
        customer.setCreditBalance(balance);
        customers.save(customer);
        write(customerId, order.getStoreId(), order.getId(), SALE, amount, balance);
    }

    @Transactional
    public void reverseSale(OrderEntity order) {
        if (order.getCustomerId() == null || order.getId() == null) {
            return;
        }
        var sale = entries.findFirstByOrderIdAndEntryTypeOrderByIdDesc(order.getId(), SALE);
        if (sale.isEmpty() || entries.findFirstByOrderIdAndEntryTypeOrderByIdDesc(order.getId(), REVERSAL).isPresent()) {
            return;
        }
        BigDecimal amount = sale.get().getAmount();
        CustomerEntity customer = lock(order.getCustomerId());
        if (customer.getCreditBalance().compareTo(amount) < 0) {
            throw new IllegalStateException("This credit sale cannot be reversed because the customer already repaid it");
        }
        BigDecimal balance = customer.getCreditBalance().subtract(amount);
        customer.setCreditBalance(balance);
        customers.save(customer);
        write(order.getCustomerId(), order.getStoreId(), order.getId(), REVERSAL, amount, balance);
    }

    @Transactional
    public CustomerCreditDTO repay(Long customerId, long amountMinor) {
        if (amountMinor <= 0) {
            throw new IllegalArgumentException("Repayment must be greater than zero");
        }
        CustomerEntity customer = lock(customerId);
        requireCustomerAccess(customer);
        Long storeId = customer.getStoreId();
        if (storeId == null) {
            throw new IllegalArgumentException("Credit repayment needs a store customer");
        }
        security.validateStoreAccess(storeId);
        capabilities.require(storeId, Capability.CREDIT);
        BigDecimal amount = BigDecimal.valueOf(amountMinor, 2).setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(customer.getCreditBalance()) > 0) {
            throw new IllegalArgumentException("Repayment cannot be more than the outstanding credit");
        }
        BigDecimal balance = customer.getCreditBalance().subtract(amount);
        customer.setCreditBalance(balance);
        customers.save(customer);
        write(customerId, storeId, null, REPAYMENT, amount, balance);
        return overview(customerId);
    }

    public CustomerCreditDTO overview(Long customerId) {
        CustomerEntity customer = customers.findById(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));
        requireCustomerAccess(customer);
        return new CustomerCreditDTO(
                customer.getId(),
                customer.getCreditBalance().doubleValue(),
                entries.findByCustomerIdOrderByIdDesc(customerId).stream().map(this::toDto).toList());
    }

    private CustomerEntity lock(Long customerId) {
        return customers.findByIdForUpdate(customerId)
                .orElseThrow(() -> new EntityNotFoundException("Customer not found"));
    }

    private void requireCustomerAccess(CustomerEntity customer) {
        if (customer.getStoreId() != null) {
            security.validateStoreAccess(customer.getStoreId());
        } else if (customer.getBusinessId() != null) {
            security.validateBusinessAccess(customer.getBusinessId());
        } else if (!security.isSystemAdmin()) {
            throw new AccessDeniedException("Customer has no store/business scope");
        }
    }

    private void write(Long customerId, Long storeId, Long orderId, String type, BigDecimal amount, BigDecimal balance) {
        CustomerCreditEntryEntity entry = new CustomerCreditEntryEntity();
        entry.setCustomerId(customerId);
        entry.setStoreId(storeId);
        entry.setOrderId(orderId);
        entry.setEntryType(type);
        entry.setAmount(amount);
        entry.setBalanceAfter(balance);
        entry.setCreatedAt(LocalDateTime.now());
        entry.setCreatedBy(security.getCurrentUserId());
        entries.save(entry);
    }

    private CustomerCreditEntryDTO toDto(CustomerCreditEntryEntity entry) {
        return new CustomerCreditEntryDTO(entry.getId(), entry.getStoreId(), entry.getOrderId(),
                entry.getEntryType(), entry.getAmount().doubleValue(), entry.getBalanceAfter().doubleValue(),
                entry.getCreatedAt());
    }

    private static BigDecimal payable(OrderEntity order) {
        if (order.getTotalAmount() == null || order.getTotalAmount().signum() < 0) {
            throw new IllegalStateException("Order has no valid payable total");
        }
        return order.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
    }
}
