package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.application.enums.PriceType;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.service.StoreItemPriceService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreItemPriceEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.inventorymanagement.infra.entity.ProductLotEntity;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class StoreItemPriceServiceImpl implements StoreItemPriceService {

    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    private final ProductLotRepository productLotRepository;
    private final StoreItemPriceEntityMapper mapper;
    private final StoreItemPriceHandleRepository repository;
    private final SecurityContextService securityContextService;
    private final PackagePricingService packagePricingService;

    @Override
    public StoreItemPrice save(StoreItemPrice entity) {
        assertCanAccessItem(entity.getItemId(), entity.getItemType());
        return mapper.toDomain(repository.save(mapper.toEntity(entity)));
    }

    @Override
    public boolean hasProductPrice(Long offeringId) {
        return !repository.findActivePrices(Item.PRODUCT.getType(), offeringId, PageRequest.of(0, 1)).isEmpty();
    }

    // The enclosing offering update holds the product row lock until both writes commit.
    @Override
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void setProductPrice(Long offeringId, double price, long userId) {
        var offering = productsOfferedByStoreRepository.findById(offeringId).orElseThrow();
        validateOfferingWorkspace(offering);
        securityContextService.requireOperationalStore(offering.getStoreId());
        if (!Double.isFinite(price) || price < 0 || java.math.BigDecimal.valueOf(price).stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter a non-negative price with at most two decimal places");
        }
        var current = repository.findActivePrices(Item.PRODUCT.getType(), offeringId, PageRequest.of(0, 1));
        String permission = current.isEmpty() ? "pricing.create" : "pricing.update";
        if (!securityContextService.hasPermission(permission)) {
            throw new AccessDeniedException("Product pricing permission is required");
        }
        if (!current.isEmpty() && Objects.equals(current.get(0).getPrice(), price)) return;
        var now = LocalDateTime.now();
        current.forEach(entry -> entry.setValidTo(now));
        repository.saveAndFlush(StoreItemPriceEntity.builder()
                .itemId(offeringId).itemType(Item.PRODUCT.getType()).price(price)
                .overrideType(PriceType.DEFAULT).minQuantity(1).status(1)
                .validFrom(now).createdBy(userId).build());
        packagePricingService.refreshProduct(offering.getStoreId(), offeringId);
    }

    @Override
    @Transactional
    public void seedProductPrice(Long offeringId, double price, long userId) {
        if (hasProductPrice(offeringId)) {
            return;
        }
        var offering = productsOfferedByStoreRepository.findById(offeringId).orElseThrow();
        validateOfferingWorkspace(offering);
        securityContextService.requireOperationalStore(offering.getStoreId());
        writeSeedPrice(offeringId, Item.PRODUCT.getType(), price, userId);
        packagePricingService.refreshProduct(offering.getStoreId(), offeringId);
    }

    @Override
    public boolean hasServicePrice(Long offeringId) {
        return !repository.findActivePrices(Item.SERVICE.getType(), offeringId, PageRequest.of(0, 1)).isEmpty();
    }

    @Override
    @Transactional
    public void seedServicePrice(Long offeringId, double price, long userId) {
        if (hasServicePrice(offeringId)) {
            return;
        }
        securityContextService.requireOperationalStore(assertCanAccessStoreService(offeringId));
        writeSeedPrice(offeringId, Item.SERVICE.getType(), price, userId);
        servicesOfferedByStoreRepository.findById(offeringId)
                .ifPresent(service -> packagePricingService.refreshService(service.getStoreId(), service.getId()));
    }

    private void writeSeedPrice(Long itemId, Long itemType, double price, long userId) {
        if (!Double.isFinite(price) || price < 0 || java.math.BigDecimal.valueOf(price).stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter a non-negative price with at most two decimal places");
        }
        var now = LocalDateTime.now();
        repository.saveAndFlush(StoreItemPriceEntity.builder()
                .itemId(itemId).itemType(itemType).price(price)
                .overrideType(PriceType.DEFAULT).minQuantity(1).status(1)
                .validFrom(now).createdBy(userId).build());
    }

    @Override
    public List<StoreItemPrice> findAllByLotId(Long lotId) {
        assertCanAccessLot(lotId);
        return findAllByItemIdAndType(lotId, Item.ProductLot.getType());
    }

    @Override
    public List<StoreItemPrice> findAllByStoreProductId(Long productId) {
        var offering = productsOfferedByStoreRepository.findById(productId)
                .orElseThrow(() -> new EntityNotFoundException("Store offering not found: " + productId));
        validateOfferingWorkspace(offering);
        if (!securityContextService.hasPermission("store_product.read")) {
            throw new AccessDeniedException("Store product read permission is required");
        }
        var lots = productLotRepository.findByStoreIdAndProductId(offering.getStoreId(), productId).stream()
                .flatMap(lot -> findAllByItemIdAndType(lot.getId(), Item.ProductLot.getType()).stream());
        return java.util.stream.Stream.concat(
                findAllByItemIdAndType(productId, Item.PRODUCT.getType()).stream(), lots).toList();
    }

    @Override
    public Optional<StoreItemPrice> findByServiceId(Long serviceId) {
        assertCanAccessStoreService(serviceId);
        return findByItemIdAndType(serviceId, Item.SERVICE.getType());
    }

    @Override
    public Optional<StoreItemPrice> findByLotId(Long productLotId) {
        assertCanAccessLot(productLotId);
        return activeLotPrice(productLotId).map(mapper::toDomain);
    }

    @Override
    public List<StoreItemPrice> findAllByServiceId(Long serviceId) {
        assertCanAccessStoreService(serviceId);
        return findAllByItemIdAndType(serviceId, Item.SERVICE.getType());
    }

    @Transactional
    @Override
    public Optional<StoreItemPrice> updateServicePrice(StoreItemPrice itemPrice) {
        if (itemPrice.getItemId() == null) {
            throw new IllegalArgumentException("itemId is required");
        }
        securityContextService.requireOperationalStore(assertCanAccessStoreService(itemPrice.getItemId()));
        itemPrice.setItemType(Item.SERVICE.getType());
        Optional<StoreItemPrice> saved = updatePrice(itemPrice, Item.SERVICE.getType());
        servicesOfferedByStoreRepository.findById(itemPrice.getItemId())
                .ifPresent(service -> packagePricingService.refreshService(service.getStoreId(), service.getId()));
        return saved;
    }

    @Transactional
    @Override
    @CacheEvict(value = "latestPriceCache", key = "'product_' + #itemPrice.itemId")
    public Optional<StoreItemPrice> addLotPrice(StoreItemPrice itemPrice) {
        validateLotPrice(itemPrice);
        assertCanAccessLotForWrite(itemPrice.getItemId());
        if (activeLotPrice(itemPrice.getItemId()).isPresent()) {
            throw new IllegalStateException("A current lot price already exists");
        }
        itemPrice.setItemType(Item.ProductLot.getType());
        StoreItemPrice saved = mapper.toDomain(repository.save(mapper.toEntity(itemPrice)));
        packagePricingService.refreshLot(itemPrice.getItemId());
        return Optional.of(saved);
    }

    @Transactional
    @Override
    @CacheEvict(value = "latestPriceCache", key = "'product_' + #itemPrice.itemId")
    public Optional<StoreItemPrice> updateLotPrice(StoreItemPrice itemPrice) {
        validateLotPrice(itemPrice);
        assertCanAccessLotForWrite(itemPrice.getItemId());
        StoreItemPriceEntity existing = activeLotPrice(itemPrice.getItemId())
                .orElseThrow(() -> new EntityNotFoundException("Current lot price not found"));
        if (!Objects.equals(existing.getId(), itemPrice.getId())) {
            throw new IllegalStateException("The current lot price has changed. Reload and try again.");
        }
        itemPrice.setItemType(Item.ProductLot.getType());
        existing.setValidTo(LocalDateTime.now());
        repository.save(existing);
        StoreItemPrice saved = mapper.toDomain(repository.save(mapper.toEntity(itemPrice)));
        packagePricingService.refreshLot(itemPrice.getItemId());
        return Optional.of(saved);
    }

    @Override
    @Cacheable(value = "latestPriceCache", key = "'product_' + #productLotId", unless = "#result == null")
    @Transactional(readOnly = true)
    public StoreItemPrice getLatestPriceForProduct(Long productLotId) {
        assertCanAccessLot(productLotId);
        return repository.findActivePrices(Item.ProductLot.getType(), productLotId, PageRequest.of(0, 1))
                .stream().findFirst().map(mapper::toDomain)
                .orElseThrow(() -> new EntityNotFoundException("No active price found for product lot " + productLotId));
    }

    private Optional<StoreItemPrice> findByItemIdAndType(Long id, Long type) {
        StoreItemPriceEntity storeItemPrice = repository.findActivePrices(type, id, PageRequest.of(0, 1)).stream().findFirst().orElseThrow(() ->
                new EntityNotFoundException((type.equals(Item.SERVICE.getType()) ? "Service" : (type.equals(Item.ProductLot.getType()) ? "Product Lot" : "")) +
                        "(" + id + ":" + type + ")" + " Price not configured yet"));
        return Optional.of(mapper.toDomain(storeItemPrice));
    }

    private Optional<StoreItemPriceEntity> activeLotPrice(Long lotId) {
        return repository.findActivePrices(Item.ProductLot.getType(), lotId, PageRequest.of(0, 1))
                .stream().findFirst();
    }

    private void validateLotPrice(StoreItemPrice price) {
        if (price.getItemId() == null || price.getPrice() == null
                || !Double.isFinite(price.getPrice()) || price.getPrice() < 0) {
            throw new IllegalArgumentException("A lot and a non-negative price are required");
        }
    }

    private void assertCanAccessLotForWrite(Long lotId) {
        ProductLotEntity lot = productLotRepository.findByIdForUpdate(lotId)
                .orElseThrow(() -> new EntityNotFoundException("Product lot not found: " + lotId));
        validateLotLink(lot);
        securityContextService.requireOperationalStore(lot.getStoreId());
    }

    private List<StoreItemPrice> findAllByItemIdAndType(Long serviceId, Long type) {
        return repository.findAllByItemIdAndItemType(serviceId, type).parallelStream().map(mapper::toDomain).toList();
    }

    private Optional<StoreItemPrice> updatePrice(StoreItemPrice itemPrice, Long type) {
        List<StoreItemPriceEntity> storeItemPriceOptional = repository.findByItemIdAndItemTypeOrderByIdDesc(itemPrice.getItemId(), type);

        if (!storeItemPriceOptional.isEmpty()) {
            StoreItemPriceEntity storeItemPrice = storeItemPriceOptional.stream().findFirst().get();
            storeItemPrice.setValidTo(LocalDateTime.now());
            repository.save(storeItemPrice);
        }
        StoreItemPriceEntity saverEntity = mapper.toEntity(itemPrice);
        StoreItemPriceEntity entity = repository.save(saverEntity);
        return Optional.of(mapper.toDomain(entity));
    }

    @Override
    public List<StoreItemPrice> findLatestPricesForProductsInStores(List<Long> ids, Item item) {
        // Bulk enrichment is called only after list queries already filtered by accessible stores.
        // Do not re-resolve each id as a ProductLot (callers often pass store-offered product ids).
        return repository.findLatestPricesForItems(ids, item.getType()).stream().map(mapper::toDomain).toList();
    }

    private void assertCanAccessItem(Long itemId, Long itemType) {
        if (itemId == null || itemType == null) {
            throw new AccessDeniedException("Price item identity is required");
        }
        if (Item.ProductLot.getType().equals(itemType)) {
            assertCanAccessLotForWrite(itemId);
        } else if (Item.PRODUCT.getType().equals(itemType)) {
            var product = productsOfferedByStoreRepository.findById(itemId)
                    .orElseThrow(() -> new EntityNotFoundException("Store offering not found: " + itemId));
            validateOfferingWorkspace(product);
            securityContextService.requireOperationalStore(product.getStoreId());
        } else if (Item.SERVICE.getType().equals(itemType)) {
            securityContextService.requireOperationalStore(assertCanAccessStoreService(itemId));
        } else {
            if (!securityContextService.isSystemAdmin()) {
                throw new AccessDeniedException("Unsupported price item type for scoped access: " + itemType);
            }
        }
    }

    private void assertCanAccessLot(Long lotId) {
        var lot = productLotRepository.findById(lotId)
                .orElseThrow(() -> new EntityNotFoundException("Product lot not found: " + lotId));
        validateLotLink(lot);
    }

    private void validateLotLink(ProductLotEntity lot) {
        validateWorkspaceStore(lot.getStoreId());
        var offering = Optional.ofNullable(lot.getProductId()).flatMap(productsOfferedByStoreRepository::findById)
                .orElseThrow(() -> new EntityNotFoundException("Lot has no existing store offering"));
        if (!Objects.equals(offering.getStoreId(), lot.getStoreId())) {
            throw new IllegalStateException("Lot store does not match its store offering");
        }
        validateOfferingWorkspace(offering);
    }

    private void validateOfferingWorkspace(StoreOfferedProductEntity offering) {
        validateWorkspaceStore(offering.getStoreId());
        if (UserScopeContextHolder.isPresent()) {
            var scope = UserScopeContextHolder.require();
            if ((scope.getActiveStoreId() != null && !scope.getActiveStoreId().equals(offering.getStoreId()))
                    || (scope.getActiveBusinessId() != null && !scope.getActiveBusinessId().equals(offering.getBusinessId()))) {
                throw new AccessDeniedException("Price item is outside the selected workspace");
            }
        }
    }

    private void validateWorkspaceStore(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        var allowed = securityContextService.getAccessibleStoreIds();
        if (storeId == null || (allowed != null && !allowed.contains(storeId))) {
            throw new AccessDeniedException("Price item is outside the selected workspace");
        }
    }

    private Long assertCanAccessStoreService(Long storeServiceId) {
        StoreOfferedServiceEntity service = servicesOfferedByStoreRepository.findById(storeServiceId)
                .orElseThrow(() -> new EntityNotFoundException("Store service not found: " + storeServiceId));
        securityContextService.validateStoreAccess(service.getStoreId());
        return service.getStoreId();
    }
}
