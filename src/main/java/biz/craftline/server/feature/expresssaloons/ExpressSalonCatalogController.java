package biz.craftline.server.feature.expresssaloons;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.infra.entity.StoreItemPriceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreItemPriceHandleRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BrandEntity;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.inventorymanagement.infra.entity.StoreInventoryEntity;
import biz.craftline.server.feature.inventorymanagement.infra.repository.StoreInventoryRepository;
import biz.craftline.server.util.APIResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@RestController
public class ExpressSalonCatalogController {
    private final long businessId;
    private final StoreRepository stores;
    private final ProductsOfferedByStoreRepository products;
    private final ServicesOfferedByStoreRepository services;
    private final BusinessProductJpaRepository productCatalog;
    private final BusinessServicesJpaRepository serviceCatalog;
    private final StoreInventoryRepository inventory;
    private final ProductSellingPriceResolver productPrices;
    private final StoreItemPriceHandleRepository servicePrices;

    public ExpressSalonCatalogController(
            @Value("${app.express-saloons.business-id:0}") long businessId,
            StoreRepository stores, ProductsOfferedByStoreRepository products,
            ServicesOfferedByStoreRepository services, BusinessProductJpaRepository productCatalog,
            BusinessServicesJpaRepository serviceCatalog, StoreInventoryRepository inventory,
            ProductSellingPriceResolver productPrices, StoreItemPriceHandleRepository servicePrices) {
        this.businessId = businessId;
        this.stores = stores;
        this.products = products;
        this.services = services;
        this.productCatalog = productCatalog;
        this.serviceCatalog = serviceCatalog;
        this.inventory = inventory;
        this.productPrices = productPrices;
        this.servicePrices = servicePrices;
    }

    @GetMapping("/api/express-saloons/catalog")
    @Transactional(readOnly = true)
    public ResponseEntity<APIResponse<List<Branch>>> catalog() {
        List<Branch> branches = new ArrayList<>();
        if (businessId <= 0) {
            return APIResponse.success(branches);
        }
        for (var store : stores.findByBusinessId(businessId)) {
            if (store.getStatus() != 1 || store.getBusiness().getStatus() != 1
                    || !"Express Saloons".equals(store.getBusiness().getBusinessName())) {
                continue;
            }

            List<Product> retail = new ArrayList<>();
            for (var offering : products.findProductsByStoreIdInList(List.of(store.getId()))) {
                if (!Objects.equals(offering.getBusinessId(), businessId)) {
                    continue;
                }
                productCatalog.findById(offering.getBusinessProductId())
                        .filter(item -> item.getStatus() == 1 && belongsToBusiness(item.getBusinessId()))
                        .ifPresent(item -> {
                            int available = inventory.findByStoreIdAndProductId(store.getId(), offering.getId())
                                    .map(StoreInventoryEntity::getAvailable).orElse(0);
                            Double price = productPrices.resolve(store.getId(), offering.getId(), item.getId())
                                    .map(StoreItemPrice::getPrice).orElse(null);
                            retail.add(new Product(offering.getId(), text(offering.getAliasName(), item.getName()),
                                    text(offering.getDescription(), item.getDescription()),
                                    text(offering.getThumbnailUrl(), item.getThumbnailUrl()),
                                    item.getCategories().stream().map(CategoryEntity::getName).toList(),
                                    item.getBrands().stream().map(BrandEntity::getName).toList(),
                                    item.getMrp(), price, Math.max(0, available),
                                    biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.orEmpty(item.getSearchNames())));
                        });
            }

            List<Service> menu = new ArrayList<>();
            for (var offering : services.findByStoreId(store.getId()).orElse(List.of())) {
                if (offering.getStatus() != 1 || !Objects.equals(offering.getBusinessId(), businessId)
                        || "HOME".equals(offering.getVisitLocation())) {
                    continue;
                }
                serviceCatalog.findById(offering.getBusinessServiceId())
                        .filter(item -> item.getStatus() == 1 && belongsToBusiness(item.getBusinessId()))
                        .ifPresent(item -> {
                            Double price = servicePrices.findActivePrices(Item.SERVICE.getType(), offering.getId(),
                                            PageRequest.of(0, 1)).stream().findFirst()
                                    .map(StoreItemPriceEntity::getPrice).orElse(null);
                            menu.add(new Service(offering.getId(), text(offering.getAliasName(), item.getServiceName()),
                                    text(offering.getDescription(), item.getDescription()),
                                    text(offering.getThumbnailUrl(), item.getThumbnailUrl()),
                                    item.getCategories().stream().map(CategoryEntity::getName).toList(),
                                    item.getMinCost(), price, item.getDuration(),
                                    biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.orEmpty(item.getSearchNames())));
                        });
            }
            retail.sort(Comparator.comparing(Product::name, String.CASE_INSENSITIVE_ORDER));
            menu.sort(Comparator.comparing(Service::name, String.CASE_INSENSITIVE_ORDER));
            branches.add(new Branch(store.getId(), store.getStoreName(), store.getAddress(), store.getHours(),
                    store.getPhone(), store.getEmail(), retail, menu));
        }
        branches.sort(Comparator.comparing(Branch::name, String.CASE_INSENSITIVE_ORDER));
        return APIResponse.success(branches);
    }

    private boolean belongsToBusiness(Long ownerId) {
        return ownerId == null || ownerId == 0 || ownerId == businessId;
    }

    private static String text(String preferred, String fallback) {
        return preferred == null || preferred.isBlank() ? fallback : preferred;
    }

    public record Branch(long id, String name, String address, String hours, String phone, String email,
                         List<Product> products, List<Service> services) {}
    public record Product(long id, String name, String description, String image, List<String> categories,
                          List<String> brands, Float mrp, Double price, int available, List<String> searchNames) {}
    public record Service(long id, String name, String description, String image, List<String> categories,
                          Float startingPrice, Double price, Long durationMinutes, List<String> searchNames) {}
}
