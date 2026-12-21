package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderItemService;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.mapper.OrderItemEntityMapper;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class OrderItemServiceImpl implements OrderItemService {
    private final StoreRepository stores;
    private final OrderItemRepository repository;
    private final SecurityContextService securityContextService;

    @Autowired
    public OrderItemServiceImpl(OrderItemRepository repository, SecurityContextService securityContextService, StoreRepository stores) {
        this.stores = stores;
        this.repository = repository;
        this.securityContextService = securityContextService;
    }

    @Override
    public List<OrderItem> getAllOrderItems() {
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        return repository.findAll().stream()
                .filter(entity -> isAccessible(entity, accessibleStoreIds))
                .map(OrderItemEntityMapper::toModel)
                .collect(Collectors.toList());
    }

    @Override
    public OrderItem getOrderItem(Long id) {
        return repository.findById(id)
                .filter(entity -> {
                    validateAccess(entity);
                    return true;
                })
                .map(OrderItemEntityMapper::toModel)
                .orElse(null);
    }

    @Override
    @Transactional
    public OrderItem addOrderItem(OrderItem orderItem) {
        OrderItemEntity entity = OrderItemEntityMapper.toEntity(orderItem);
        if (entity.getOrder() == null || entity.getOrder().getStoreId() == null) {
            if (!securityContextService.isSystemAdmin()) {
                throw new org.springframework.security.access.AccessDeniedException(
                        "Order item must be linked to a store-scoped order");
            }
        } else {
            validateWrite(entity);
        }
        OrderItemEntity saved = repository.save(entity);
        return OrderItemEntityMapper.toModel(saved);
    }

    @Override
    @Transactional
    public OrderItem updateOrderItem(Long id, OrderItem orderItem) {
        OrderItemEntity existing = repository.findById(id).orElse(null);
        if (existing == null) return null;
        validateWrite(existing);
        OrderItemEntity entity = OrderItemEntityMapper.toEntity(orderItem);
        entity.setId(id);
        OrderItemEntity saved = repository.save(entity);
        return OrderItemEntityMapper.toModel(saved);
    }

    @Override
    @Transactional
    public void deleteOrderItem(Long id) {
        repository.findById(id).ifPresent(entity -> {
            validateWrite(entity);
            repository.deleteById(id);
        });
    }

    private void validateWrite(OrderItemEntity entity) {
        validateAccess(entity);
        if (entity.getOrder() != null && entity.getOrder().getStoreId() != null
                && !Integer.valueOf(1).equals(stores.lockSalesStatus(entity.getOrder().getStoreId()))) {
            throw new IllegalStateException("Store is inactive. Order items cannot be changed.");
        }
    }

    private void validateAccess(OrderItemEntity entity) {
        if (entity.getOrder() != null && entity.getOrder().getStoreId() != null) {
            securityContextService.validateStoreAccess(entity.getOrder().getStoreId());
            return;
        }
        if (!securityContextService.isSystemAdmin()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Order item is not linked to an accessible store");
        }
    }

    private boolean isAccessible(OrderItemEntity entity, List<Long> accessibleStoreIds) {
        if (accessibleStoreIds == null) {
            return true; // SYSTEM_ADMIN
        }
        if (entity.getOrder() == null || entity.getOrder().getStoreId() == null) {
            return false;
        }
        return accessibleStoreIds.contains(entity.getOrder().getStoreId());
    }
}
