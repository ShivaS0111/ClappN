package biz.craftline.server.feature.inventorymanagement.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLot;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLotTransaction;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.inventorymanagement.domain.service.StoreInventoryService;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotTransactionEntity;
import biz.craftline.server.feature.inventorymanagement.infra.mapper.ProductLotEntityMapper;
import biz.craftline.server.feature.inventorymanagement.infra.mapper.ProductLotTransactionEntityMapper;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotTransactionRepository;
import biz.craftline.server.feature.inventorymanagement.application.enums.TransactionType;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ProductLotServiceImpl implements ProductLotService {

    private final ProductLotRepository lotRepository;
    private final ProductsOfferedByStoreRepository offerings;
    private final ProductLotTransactionRepository transactionRepository;
    private final StoreInventoryService storeInventoryService;
    private final CapabilityEngine capabilities;
    private final SecurityContextService securityContextService;
    private final biz.craftline.server.feature.businessstore.application.service.PackagePricingService packagePricingService;

    private final ProductLotTransactionEntityMapper productLotTransactionEntityMapper;
    private final ProductLotEntityMapper productLotEntityMapper;

    @Transactional(Transactional.TxType.REQUIRED)
    @Override
    public ProductLot createLot(ProductLot lot) {
        var offering = requireOffering(lot.getProductId(), true);
        if (!Objects.equals(offering.getStoreId(), lot.getStoreId())) {
            throw new IllegalArgumentException("Lot store must match the store offering");
        }

        ProductLotEntity lotEntity = productLotEntityMapper.toEntity(lot);
        ProductLotEntity savedLotEntity= lotRepository.save(lotEntity);

        storeInventoryService.addStock(
                savedLotEntity.getStoreId(),
                savedLotEntity.getProductId(),
                lot.getQuantity(),
                "PURCHASE",
                String.valueOf(savedLotEntity.getId()),
                "Lot created");
        packagePricingService.refreshProduct(savedLotEntity.getStoreId(), savedLotEntity.getProductId());
        return productLotEntityMapper.toDomain( savedLotEntity );
    }

    @Override
    public ProductLot getLotById(Long id) {
        ProductLotEntity lotEntity = lotRepository.findById(id)
                .orElseThrow(()-> new RuntimeException("Lot not found for id:"+id));
        securityContextService.validateStoreAccess(lotEntity.getStoreId());
        return productLotEntityMapper.toDomain( lotEntity );
    }

    @Override
    public List<ProductLot> getAllActiveLots(Long storeProductId) {
        var offering = requireOffering(storeProductId, false);
        return lotRepository.findByStoreIdAndProductIdAndActive(offering.getStoreId(), storeProductId, 1)
                .stream().map(productLotEntityMapper::toDomain).toList();
    }

    @Override
    public List<ProductLot> getAllLots(Long storeProductId) {
        var offering = requireOffering(storeProductId, false);
        return lotRepository.findByStoreIdAndProductId(offering.getStoreId(), storeProductId)
                .stream().map(productLotEntityMapper::toDomain).toList();
    }

    @Override
    public List<ProductLot> listLotsForStore(Long storeId) {
        if (storeId == null) throw new IllegalArgumentException("Store is required");
        securityContextService.validateStoreAccess(storeId);
        var allowed = securityContextService.getAccessibleStoreIds();
        if (allowed != null && !allowed.contains(storeId)) {
            throw new AccessDeniedException("Store is outside the selected workspace");
        }
        if (UserScopeContextHolder.isPresent()) {
            var scope = UserScopeContextHolder.require();
            if (scope.getActiveStoreId() != null && !scope.getActiveStoreId().equals(storeId)) {
                throw new AccessDeniedException("Store is outside the selected workspace");
            }
        }
        return lotRepository.findByStoreId(storeId)
                .stream().map(productLotEntityMapper::toDomain).toList();
    }

    private StoreOfferedProductEntity requireOffering(Long offeringId, boolean forWrite) {
        if (offeringId == null) throw new IllegalArgumentException("Store offering is required");
        var offering = (forWrite ? offerings.findByIdForUpdate(offeringId) : offerings.findById(offeringId))
                .orElseThrow(() -> new EntityNotFoundException("Store offering not found: " + offeringId));
        securityContextService.validateStoreAccess(offering.getStoreId());
        if (forWrite) {
            securityContextService.requireOperationalStore(offering.getStoreId());
            capabilities.require(offering.getStoreId(), Capability.LOT_MANAGEMENT);
        }
        var allowed = securityContextService.getAccessibleStoreIds();
        if (offering.getStoreId() == null || (allowed != null && !allowed.contains(offering.getStoreId()))) {
            throw new AccessDeniedException("Store offering is outside the selected workspace");
        }
        if (UserScopeContextHolder.isPresent()) {
            var scope = UserScopeContextHolder.require();
            if ((scope.getActiveStoreId() != null && !scope.getActiveStoreId().equals(offering.getStoreId()))
                    || (scope.getActiveBusinessId() != null && !scope.getActiveBusinessId().equals(offering.getBusinessId()))) {
                throw new AccessDeniedException("Store offering is outside the selected workspace");
            }
        }
        return offering;
    }

    @Override
    @Transactional
    public ProductLot updateLot(ProductLot lot) {
        ProductLotEntity existing = lotRepository.findByIdForUpdate(lot.getId())
                .orElseThrow(() -> new IllegalArgumentException("Lot not found for id:" + lot.getId()));
        securityContextService.validateStoreAccess(existing.getStoreId());
        securityContextService.requireOperationalStore(existing.getStoreId());
        capabilities.require(existing.getStoreId(), Capability.LOT_MANAGEMENT);
        securityContextService.validateStoreAccess(lot.getStoreId());
        if (!Objects.equals(existing.getStoreId(), lot.getStoreId())
                || !Objects.equals(existing.getProductId(), lot.getProductId())) {
            throw new IllegalArgumentException("A lot cannot be moved to another store or product");
        }
        // Reservation and sale counters belong to the transaction workflow.
        lot.setBlocked(existing.getBlocked());
        lot.setSold(existing.getSold());
        if (lot.getMrp() == null) {
            lot.setMrp(existing.getMrp());
        }
        ProductLotEntity lotEntity = productLotEntityMapper.toEntity(lot);
        int delta = lotEntity.getQuantity() - existing.getQuantity();
        if (delta != 0) {
            storeInventoryService.adjustLotQuantity(existing.getStoreId(), existing.getProductId(),
                    delta, "LOT_UPDATE", String.valueOf(existing.getId()), "Lot quantity updated");
        }
        ProductLotEntity savedLotEntity = lotRepository.save(lotEntity);
        packagePricingService.refreshProduct(savedLotEntity.getStoreId(), savedLotEntity.getProductId());
        return productLotEntityMapper.toDomain(savedLotEntity);
    }

    @Override
    @Transactional
    public boolean deleteLot(Long id) {
        return lotRepository.findByIdForUpdate(id).map(entity -> {
            securityContextService.validateStoreAccess(entity.getStoreId());
            securityContextService.requireOperationalStore(entity.getStoreId());
            capabilities.require(entity.getStoreId(), Capability.LOT_MANAGEMENT);
            if (entity.getBlocked() != 0 || entity.getSold() != 0 || transactionRepository.existsByProductLot(entity)) {
                throw new IllegalStateException("Cannot delete a lot with reservations, sales, or transaction history");
            }
            if (entity.getQuantity() != 0) {
                storeInventoryService.adjustLotQuantity(entity.getStoreId(), entity.getProductId(),
                        -entity.getQuantity(), "LOT_DELETE", String.valueOf(id), "Lot deleted");
            }
            lotRepository.deleteById(id);
            packagePricingService.refreshProduct(entity.getStoreId(), entity.getProductId());
            return true;
        }).orElse(false);
    }


    @Override
    @Transactional
    public void productLotBlock(Long lotId, int allocate, String orderAlloc, Long orderItemId) {
        recordTransaction(lotId, TransactionType.BLOCK, allocate,
                "ORDER_ALLOC("+orderAlloc+") for orderItemId: " + orderItemId,
                orderItemId+"",
                currentActorId());
    }

    @Override
    @Transactional
    public ProductLotTransaction recordTransaction(Long lotId, TransactionType type, int quantityChange,
                                                   String reason, String referenceId, long performedBy) {
        ProductLotEntity lot = lotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> new RuntimeException("Lot not found: " + lotId));
        securityContextService.validateStoreAccess(lot.getStoreId());

        if (type != TransactionType.UNBLOCK) securityContextService.requireOperationalStore(lot.getStoreId());
        int before = lot.getAvailable();

        switch (type) {
            case BLOCK -> {
                if (quantityChange > lot.getAvailable()) {
                    throw new IllegalArgumentException("Insufficient stock in lot");
                }
                lot.setBlocked(lot.getBlocked() + quantityChange);
                storeInventoryService.adjustBlocked(lot.getStoreId(), lot.getProductId(), quantityChange, "BLOCK");
            }
            case UNBLOCK -> {
                lot.setBlocked(lot.getBlocked() - quantityChange);
                storeInventoryService.adjustBlocked(lot.getStoreId(), lot.getProductId(), -quantityChange, "UNBLOCK");
            }
            case SOLD -> {
                lot.setSold(lot.getSold() + quantityChange);
                storeInventoryService.adjustForSale(lot.getStoreId(), lot.getProductId(), quantityChange, "ORDER", referenceId, reason);
            }
            case RETURN -> {
                lot.setSold(lot.getSold() - quantityChange);
                storeInventoryService.addStock(lot.getStoreId(), lot.getProductId(), quantityChange, "RETURN", referenceId, reason);
            }
            case ADJUST -> {
                lot.setQuantity(lot.getQuantity() + quantityChange);
                storeInventoryService.addStock(lot.getStoreId(), lot.getProductId(), quantityChange, "ADJUST", referenceId, reason);
            }
            default -> throw new IllegalArgumentException("Invalid transaction type");
        }


        int after = lot.getAvailable();
        lotRepository.save(lot);

        ProductLotTransactionEntity tx = ProductLotTransactionEntity.builder()
                .productLot(lot)
                .type(type)
                .quantityChange(quantityChange)
                .beforeQuantity(before)
                .afterQuantity(after)
                .unitPrice(BigDecimal.valueOf(lot.getUnitPrice()))
                .reason(reason)
                .referenceId(referenceId)
                .performedBy(performedBy)
                .correlationId("CORR-" + System.currentTimeMillis())
                .createdAt(LocalDateTime.now())
                .build();

        ProductLotTransactionEntity transactionEntity = transactionRepository.save(tx);
        return productLotTransactionEntityMapper.toDomain( transactionEntity );
    }

    private long currentActorId() {
        try {
            Long userId = securityContextService.getCurrentUserId();
            return userId != null ? userId : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }


    @Override
    @Transactional
    public List<ProductLotTransaction> getTransactionsForLot(Long lotId) {
        ProductLotEntity lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new RuntimeException("Lot not found"));
        securityContextService.validateStoreAccess(lot.getStoreId());
        return transactionRepository.findByProductLot(lot).stream()
                .map(productLotTransactionEntityMapper::toDomain)
                .toList();
    }


    @Override
    @Transactional
    public List<ProductLot> findAvailableLotsForAllocation(Long storeId, Long productId) {
        return lotRepository.findAvailableLotsInFefoOrderForUpdate(storeId, productId, Pageable.unpaged())
                .stream().map(productLotEntityMapper::toDomain).toList();
    }
}
