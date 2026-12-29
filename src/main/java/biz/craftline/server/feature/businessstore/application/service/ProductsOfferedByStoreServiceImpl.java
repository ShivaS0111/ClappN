package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businessstore.domain.service.ProductsOfferedByStoreService;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import biz.craftline.server.feature.businessstore.domain.service.StoreService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreProductEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import biz.craftline.server.util.UserUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.domain.service.StoreItemPriceService;
import biz.craftline.server.feature.businesstype.application.service.CatalogMrp;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import java.util.HashMap;
import java.util.Objects;
import java.util.List;
import java.util.Optional;

@RequiredArgsConstructor
@Service
public class ProductsOfferedByStoreServiceImpl implements ProductsOfferedByStoreService {

    private final StoreProductEntityMapper mapper;
    private final ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    private final BusinessProductJpaRepository businessProductJpaRepository;
    private final ProductSellingPriceResolver productSellingPriceResolver;
    private final StoreService storeService;
    private final UserService userService;
    private final SecurityContextService securityContextService;
    private final StoreOfferingAssignSupport assignSupport;
    private final ProductLotRepository lotRepository;
    private final StoreItemPriceService prices;

    @Override
    public List<StoreOfferedProduct> findAll() {
        List<StoreOfferedProduct> list = productsOfferedByStoreRepository.findAll().stream()
                .map(mapper::toDomain).toList();
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds != null) {
            list = list.stream()
                    .filter(p -> p.getStoreId() != null && accessibleStoreIds.contains(p.getStoreId()))
                    .toList();
        }
        return findProductsLatestPrices(list);
    }

    @Override
    @Transactional
    public void deleteStoreProductById(Long id) {
        var offering = productsOfferedByStoreRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Store product not found with id: " + id));
        securityContextService.validateStoreAccess(offering.getStoreId());
        securityContextService.requireOperationalStore(offering.getStoreId());
        assertNoLinkedLots(id);
        productsOfferedByStoreRepository.deleteById(id);
    }

    @Override
    public Optional<List<StoreOfferedProduct>> findProductsByStoreId(Long id) {
        securityContextService.validateStoreAccess(id);
        List<StoreOfferedProductEntity> entities = productsOfferedByStoreRepository.findProductsByStoreId(id)
                .orElse(List.of());
        return Optional.of(findProductsLatestPrices(entities.stream().map(mapper::toDomain).toList()));
    }

    @Override
    public List<StoreOfferedProduct> searchProductByKeyword(String searchTerm) {
        List<StoreOfferedProduct> results = productsOfferedByStoreRepository.searchByKeyword(searchTerm)
                .stream().map(mapper::toDomain).toList();
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds != null) {
            results = results.stream()
                    .filter(p -> p.getStoreId() != null && accessibleStoreIds.contains(p.getStoreId()))
                    .toList();
        }
        return findProductsLatestPrices(results);
    }

    @Override
    public List<StoreOfferedProduct> searchProductByStoreIdAndKeyword(Long storeId, String searchTerm) {
        securityContextService.validateStoreAccess(storeId);
        List<StoreOfferedProductEntity> entities = productsOfferedByStoreRepository
                .searchByStoreIdAndKeyword(storeId.toString(), searchTerm);
        return findProductsLatestPrices(entities.stream().map(mapper::toDomain).toList());
    }

    @Override
    @Transactional
    public StoreOfferedProduct save(StoreOfferedProduct domain) {
        BusinessProductEntity master = prepareForAssign(domain, null);
        long userId = getCurrentUserId();
        StoreOfferedProductEntity entity = mapper.toEntity(domain);
        entity.setId(null);
        entity.setCreatedBy(userId);
        var saved = productsOfferedByStoreRepository.save(entity);
        seedOfferingPrice(saved.getId(), domain, master, userId);
        return findProductsLatestPrices(List.of(mapper.toDomain(saved))).get(0);
    }

    @Override
    @Transactional
    public List<StoreOfferedProduct> save(List<StoreOfferedProduct> domains) {
        return domains.stream().map(this::save).toList();
    }

    @Override
    @Transactional
    public StoreOfferedProduct update(Long id, StoreOfferedProduct domain) {
        StoreOfferedProductEntity existing = productsOfferedByStoreRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException("Store product not found with id: " + id));
        securityContextService.validateStoreAccess(existing.getStoreId());
        securityContextService.requireOperationalStore(existing.getStoreId());

        domain.setId(id);
        if (domain.getStoreId() == null) {
            domain.setStoreId(existing.getStoreId());
        }
        if (domain.getBusinessProductId() == null) {
            domain.setBusinessProductId(existing.getBusinessProductId());
        }
        if (!Objects.equals(existing.getStoreId(), domain.getStoreId())
                || !Objects.equals(existing.getBusinessProductId(), domain.getBusinessProductId())) {
            assertNoLinkedLots(id);
            if (prices.hasProductPrice(id)) {
                throw new IllegalArgumentException("A priced offering cannot be moved to another store or product");
            }
        }
        BusinessProductEntity master = prepareForAssign(domain, id);

        long userId = getCurrentUserId();
        StoreOfferedProductEntity entity = mapper.toEntity(domain);
        entity.setId(id);
        entity.setCreatedBy(existing.getCreatedBy() != null ? existing.getCreatedBy() : userId);
        var saved = mapper.toDomain(productsOfferedByStoreRepository.save(entity));
        if (domain.getPrice() == null || domain.getPrice().getPrice() == null) return saved;
        double amount = domain.getPrice().getPrice();
        CatalogMrp.validate(master.getMrp(), amount);
        prices.setProductPrice(id, amount, userId);
        return findProductsLatestPrices(List.of(saved)).get(0);
    }

    @Override
    public StoreOfferedProduct findById(Long id) {
        StoreOfferedProductEntity entity = productsOfferedByStoreRepository.findById(id).orElseThrow(
                () -> new IllegalArgumentException("Product not found with id: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        StoreOfferedProduct product = mapper.toDomain(entity);
        return findProductsLatestPrices(List.of(product)).get(0);
    }

    @Override
    public Optional<List<StoreOfferedProduct>> findProductsByBusinessId(Long businessId) {
        securityContextService.validateBusinessAccess(businessId);
        return Optional.of(findProductsLatestPrices(productsOfferedByStoreRepository.findByBusinessId(businessId)
                .orElse(List.of())
                .stream().map(mapper::toDomain).toList()));
    }

    @Override
    @Transactional
    public List<StoreOfferedProduct> assignToStores(Long businessId, Long businessProductId,
                                                    List<Long> storeIds, boolean allStores,
                                                    String aliasName, String description, int status) {
        if (businessId == null) {
            throw new IllegalArgumentException("businessId is required");
        }
        if (businessProductId == null) {
            throw new IllegalArgumentException("catalogItemId / businessProductId is required");
        }
        securityContextService.validateBusinessAccess(businessId);

        List<Long> targets;
        if (allStores) {
            targets = storeService.findStoresByBusiness(businessId).stream().map(Store::getId).toList();
        } else {
            if (storeIds == null || storeIds.isEmpty()) {
                throw new IllegalArgumentException("storeIds is required unless allStores=true");
            }
            targets = storeIds;
        }
        if (targets.isEmpty()) {
            throw new IllegalArgumentException("No target stores to assign");
        }

        List<StoreOfferedProduct> created = new java.util.ArrayList<>();
        for (Long storeId : targets) {
            securityContextService.requireOperationalStore(storeId);
            Store store = storeService.findById(storeId)
                    .orElseThrow(() -> new IllegalArgumentException("Store not found: " + storeId));
            Long storeBiz = store.getBusiness() != null ? store.getBusiness().getId() : null;
            if (storeBiz == null || !storeBiz.equals(businessId)) {
                throw new IllegalArgumentException("Store " + storeId + " is not under business " + businessId);
            }
            if (productsOfferedByStoreRepository.existsByStoreIdAndBusinessProductId(storeId, businessProductId)) {
                continue; // already assigned — idempotent
            }
            StoreOfferedProduct domain = StoreOfferedProduct.builder()
                    .storeId(storeId)
                    .businessId(businessId)
                    .businessProductId(businessProductId)
                    .aliasName(aliasName)
                    .description(description)
                    .status(status)
                    .build();
            created.add(save(domain));
        }
        return created;
    }

    @Override
    @Transactional
    public int unassignFromStores(Long businessId, Long businessProductId,
                                  List<Long> storeIds, boolean allStores) {
        if (businessId == null) {
            throw new IllegalArgumentException("businessId is required");
        }
        if (businessProductId == null) {
            throw new IllegalArgumentException("catalogItemId / businessProductId is required");
        }
        securityContextService.validateBusinessAccess(businessId);

        List<Long> targets;
        if (allStores) {
            targets = storeService.findStoresByBusiness(businessId).stream().map(Store::getId).toList();
        } else {
            if (storeIds == null || storeIds.isEmpty()) {
                throw new IllegalArgumentException("storeIds is required unless allStores=true");
            }
            targets = storeIds;
        }

        int removed = 0;
        for (Long storeId : targets) {
            securityContextService.requireOperationalStore(storeId);
            Store store = storeService.findById(storeId)
                    .orElseThrow(() -> new IllegalArgumentException("Store not found: " + storeId));
            Long storeBiz = store.getBusiness() != null ? store.getBusiness().getId() : null;
            if (storeBiz == null || !storeBiz.equals(businessId)) {
                throw new IllegalArgumentException("Store " + storeId + " is not under business " + businessId);
            }
            securityContextService.validateStoreAccess(storeId);
            var offering = productsOfferedByStoreRepository.findByStoreAndProductForUpdate(storeId, businessProductId);
            if (offering.isPresent()) {
                assertNoLinkedLots(offering.get().getId());
                productsOfferedByStoreRepository.deleteById(offering.get().getId());
                removed++;
            }
        }
        return removed;
    }

    private void assertNoLinkedLots(Long offeringId) {
        if (lotRepository.existsByProductId(offeringId)) {
            throw new IllegalStateException("Cannot remove or change the store or base product of an offering with linked lots");
        }
    }

    public List<StoreOfferedProduct> findProductsLatestPrices(List<StoreOfferedProduct> products) {
        if (products == null || products.isEmpty()) {
            return products;
        }
        var masters = new HashMap<Long, BusinessProductEntity>();
        var masterIds = products.stream().map(StoreOfferedProduct::getBusinessProductId)
                .filter(Objects::nonNull).distinct().toList();
        if (!masterIds.isEmpty()) {
            businessProductJpaRepository.findAllById(masterIds).forEach(master -> masters.put(master.getId(), master));
        }
        for (StoreOfferedProduct product : products) {
            BusinessProductEntity master = masters.get(product.getBusinessProductId());
            if (master != null && (master.getBusinessId() == null || Objects.equals(master.getBusinessId(), product.getBusinessId()))) {
                product.setGstDefaults(master.getGstDefaults());
            }
            product.setPrice(productSellingPriceResolver.resolve(product.getStoreId(), product.getId(),
                    product.getBusinessProductId()).orElse(null));
            product.setMrp(resolveOfferingMrp(master, product.getPrice()));
            product.setStockTracked(product.getId() != null && lotRepository.existsByProductId(product.getId()));
        }
        return products;
    }

    private void seedOfferingPrice(Long offeringId, StoreOfferedProduct domain, BusinessProductEntity master, long userId) {
        Double amount = domain.getPrice() != null ? domain.getPrice().getPrice() : null;
        if (amount == null && master.getAmount() != null) {
            amount = master.getAmount().doubleValue();
        }
        if (amount == null) {
            return;
        }
        CatalogMrp.validate(master.getMrp(), amount);
        prices.seedProductPrice(offeringId, amount, userId);
    }

    private Double resolveOfferingMrp(BusinessProductEntity master, StoreItemPrice price) {
        Double mrp = master != null && master.getMrp() != null ? master.getMrp().doubleValue() : null;
        if (price != null && Objects.equals(price.getItemType(), Item.ProductLot.getType()) && price.getItemId() != null) {
            var lot = lotRepository.findById(price.getItemId());
            if (lot.isPresent() && lot.get().getMrp() != null) {
                return lot.get().getMrp();
            }
        }
        return mrp;
    }

    private BusinessProductEntity prepareForAssign(StoreOfferedProduct domain, Long existingOfferingId) {
        if (domain.getBusinessProductId() == null) {
            throw new IllegalArgumentException("businessProductId is required");
        }

        securityContextService.requireOperationalStore(domain.getStoreId());
        Long businessId = assignSupport.resolveAndValidateStoreBusiness(
                domain.getStoreId(), domain.getBusinessId());
        domain.setBusinessId(businessId);

        BusinessProductEntity master = businessProductJpaRepository.findById(domain.getBusinessProductId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Business product not found: " + domain.getBusinessProductId()));

        if (master.getBusinessId() != null && !master.getBusinessId().equals(businessId)) {
            throw new IllegalArgumentException(
                    "Product " + domain.getBusinessProductId()
                            + " belongs to business " + master.getBusinessId()
                            + ", not store business " + businessId);
        }

        Long catalogTypeId = master.getBusinessType() != null ? master.getBusinessType().getId() : null;
        assignSupport.assertBusinessTypeCompatible(
                assignSupport.storeBusinessTypeId(domain.getStoreId()),
                catalogTypeId,
                "Product");

        productsOfferedByStoreRepository
                .findByStoreIdAndBusinessProductId(domain.getStoreId(), domain.getBusinessProductId())
                .ifPresent(dup -> {
                    if (existingOfferingId == null || !dup.getId().equals(existingOfferingId)) {
                        throw new IllegalArgumentException(
                                "Product " + domain.getBusinessProductId()
                                        + " is already offered by store " + domain.getStoreId());
                    }
                });
        return master;
    }

    private Long getCurrentUserId() {
        String currentUsername = UserUtil.requireCurrentUsername();
        return userService.getUserByEmail(currentUsername)
                .map(User::getId)
                .orElseThrow(() -> new RuntimeException("Authenticated user not found in database"));
    }
}
