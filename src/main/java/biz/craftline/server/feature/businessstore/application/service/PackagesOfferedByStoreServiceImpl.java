package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedPackage;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedService;
import biz.craftline.server.feature.businessstore.domain.service.StoreOfferedPackageService;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedPackageItemEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PackagesOfferedByStoreServiceImpl implements StoreOfferedPackageService {

    private final StoreOfferedPackageRepository repository;
    private final ProductsOfferedByStoreRepository products;
    private final ServicesOfferedByStoreRepository services;
    private final CapabilityEngine capabilities;
    private final SecurityContextService securityContextService;
    private final PackagePricingService packagePricingService;

    @Override
    @Transactional
    public void deleteStorePackageById(Long id) {
        StoreOfferedPackageEntity entity = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Package not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        securityContextService.requireOperationalStore(entity.getStoreId());
        capabilities.require(entity.getStoreId(), Capability.PACKAGES);
        repository.delete(entity);
    }

    @Override
    @Transactional
    public Optional<List<StoreOfferedPackage>> findPackagesByStoreId(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        List<StoreOfferedPackage> list = repository.findByStoreId(storeId).stream()
                .map(entity -> {
                    packagePricingService.refreshPackage(entity);
                    return toDomain(entity);
                })
                .collect(Collectors.toList());
        return Optional.of(list);
    }

    @Override
    @Transactional
    public StoreOfferedPackage save(StoreOfferedPackage entity) {
        securityContextService.validateStoreAccess(entity.getStoreId());
        securityContextService.requireOperationalStore(entity.getStoreId());
        capabilities.require(entity.getStoreId(), Capability.PACKAGES);
        if (entity.getId() != null) {
            var existing = repository.findById(entity.getId())
                    .orElseThrow(() -> new IllegalArgumentException("Package not found"));
            securityContextService.requireOperationalStore(existing.getStoreId());
            capabilities.require(existing.getStoreId(), Capability.PACKAGES);
        }
        if ((entity.getItems() == null || entity.getItems().isEmpty())
                && (entity.getProducts() == null || entity.getProducts().isEmpty())
                && (entity.getServices() == null || entity.getServices().isEmpty())) {
            throw new IllegalArgumentException("A package needs at least one product or service");
        }
        if (entity.getItems() == null || entity.getItems().isEmpty()) {
            entity.setItems(legacyItems(entity));
        }
        StoreOfferedPackageEntity toSave = toEntity(entity);
        validateItemsBelongToStore(toSave);
        StoreOfferedPackage priced = new StoreOfferedPackage();
        priced.setPrice(entity.getPrice());
        packagePricingService.applyLivePrices(toSave, priced);
        if (toSave.getPrice() == null) {
            toSave.setPrice(priced.getSuggestedPrice());
        }
        toSave.setPriceReviewRequired(false);
        toSave.setPriceNotice(null);
        StoreOfferedPackageEntity saved = repository.save(toSave);
        return toDomain(saved);
    }

    @Override
    @Transactional
    public List<StoreOfferedPackage> save(List<StoreOfferedPackage> entities) {
        return entities.stream().map(this::save).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public StoreOfferedPackage findById(Long id) {
        StoreOfferedPackageEntity entity = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Package not found: " + id));
        securityContextService.validateStoreAccess(entity.getStoreId());
        packagePricingService.refreshPackage(entity);
        return toDomain(entity);
    }

    private void validateItemsBelongToStore(StoreOfferedPackageEntity pkg) {
        if (pkg.getItems() == null) return;
        for (StoreOfferedPackageItemEntity item : pkg.getItems()) {
            if ("SERVICE".equals(item.getItemType())) {
                services.findById(item.getItemId())
                        .filter(service -> pkg.getStoreId().equals(service.getStoreId()))
                        .orElseThrow(() -> new IllegalArgumentException("Service " + item.getItemId() + " is not offered by this store"));
            } else {
                products.findById(item.getItemId())
                        .filter(product -> pkg.getStoreId().equals(product.getStoreId()))
                        .orElseThrow(() -> new IllegalArgumentException("Product " + item.getItemId() + " is not offered by this store"));
            }
        }
    }

    private List<StoreOfferedPackage.PackageItem> legacyItems(StoreOfferedPackage pkg) {
        List<StoreOfferedPackage.PackageItem> items = new ArrayList<>();
        if (pkg.getProducts() != null) {
            pkg.getProducts().forEach(product -> {
                if (product.getId() == null) return;
                StoreOfferedPackage.PackageItem item = new StoreOfferedPackage.PackageItem();
                item.setItemType("PRODUCT");
                item.setItemId(product.getId());
                item.setQuantity(1);
                items.add(item);
            });
        }
        if (pkg.getServices() != null) {
            pkg.getServices().forEach(service -> {
                if (service.getId() == null) return;
                StoreOfferedPackage.PackageItem item = new StoreOfferedPackage.PackageItem();
                item.setItemType("SERVICE");
                item.setItemId(service.getId());
                item.setQuantity(1);
                items.add(item);
            });
        }
        return items;
    }

    private StoreOfferedPackage toDomain(StoreOfferedPackageEntity e) {
        StoreOfferedPackage pkg = new StoreOfferedPackage();
        pkg.setId(e.getId());
        pkg.setName(e.getName());
        pkg.setDescription(e.getDescription());
        pkg.setSearchNames(e.getSearchNames());
        pkg.setStoreId(e.getStoreId());
        pkg.setStatus(e.getStatus());
        pkg.setPrice(e.getPrice());
        pkg.setAvailable(e.getAvailable());
        pkg.setExpiresAt(e.getExpiresAt());
        pkg.setPriceReviewRequired(e.isPriceReviewRequired());
        pkg.setPriceNotice(e.getPriceNotice());
        pkg.setShowAsProduct(e.isShowAsProduct());
        pkg.setShowAsService(e.isShowAsService());
        pkg.setShowAsPackage(e.isShowAsPackage());
        packagePricingService.applyLivePrices(e, pkg);
        Set<StoreOfferedProduct> products = new HashSet<>();
        Set<StoreOfferedService> services = new HashSet<>();
        if (pkg.getItems() != null) {
            for (StoreOfferedPackage.PackageItem item : pkg.getItems()) {
                if ("SERVICE".equals(item.getItemType())) {
                    StoreOfferedService service = new StoreOfferedService();
                    service.setId(item.getItemId());
                    services.add(service);
                } else {
                    StoreOfferedProduct product = new StoreOfferedProduct();
                    product.setId(item.getItemId());
                    products.add(product);
                }
            }
        }
        pkg.setProducts(products);
        pkg.setServices(services);
        return pkg;
    }

    private StoreOfferedPackageEntity toEntity(StoreOfferedPackage pkg) {
        StoreOfferedPackageEntity e = pkg.getId() == null
                ? new StoreOfferedPackageEntity()
                : repository.findById(pkg.getId()).orElseGet(StoreOfferedPackageEntity::new);
        e.setId(pkg.getId());
        e.setName(pkg.getName());
        e.setDescription(pkg.getDescription());
        if (pkg.getSearchNames() != null) {
            e.setSearchNames(biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.clean(pkg.getSearchNames()));
        }
        e.setStoreId(pkg.getStoreId());
        e.setStatus(pkg.getStatus() != null ? pkg.getStatus() : 1);
        e.setPrice(pkg.getPrice());
        e.setAvailable(pkg.getAvailable() != null ? pkg.getAvailable() : Boolean.TRUE);
        e.setExpiresAt(pkg.getExpiresAt());
        boolean hasProduct = pkg.getItems() != null && pkg.getItems().stream().anyMatch(item -> !"SERVICE".equalsIgnoreCase(item.getItemType()));
        boolean hasService = pkg.getItems() != null && pkg.getItems().stream().anyMatch(item -> "SERVICE".equalsIgnoreCase(item.getItemType()));
        e.setShowAsProduct(pkg.getShowAsProduct() != null ? pkg.getShowAsProduct() : hasProduct);
        e.setShowAsService(pkg.getShowAsService() != null ? pkg.getShowAsService() : hasService);
        e.setShowAsPackage(pkg.getShowAsPackage() == null || pkg.getShowAsPackage());
        if (e.getItems() == null) {
            e.setItems(new ArrayList<>());
        }
        Map<String, StoreOfferedPackageItemEntity> existing = new LinkedHashMap<>();
        for (StoreOfferedPackageItemEntity item : e.getItems()) {
            existing.put(item.getItemType() + ":" + item.getItemId(), item);
        }
        Set<String> keep = new HashSet<>();
        if (pkg.getItems() != null) {
            for (StoreOfferedPackage.PackageItem item : pkg.getItems()) {
                if (item.getItemId() == null) continue;
                String type = "SERVICE".equalsIgnoreCase(item.getItemType()) ? "SERVICE" : "PRODUCT";
                String key = type + ":" + item.getItemId();
                keep.add(key);
                int quantity = item.getQuantity() == null || item.getQuantity() < 1 ? 1 : item.getQuantity();
                StoreOfferedPackageItemEntity current = existing.get(key);
                if (current != null) {
                    current.setQuantity(quantity);
                } else {
                    e.getItems().add(StoreOfferedPackageItemEntity.builder()
                            .itemType(type)
                            .itemId(item.getItemId())
                            .quantity(quantity)
                            .build());
                }
            }
        }
        e.getItems().removeIf(item -> !keep.contains(item.getItemType() + ":" + item.getItemId()));
        return e;
    }
}
