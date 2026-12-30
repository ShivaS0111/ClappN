package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.enums.Item;
import biz.craftline.server.feature.businessstore.application.service.ProductSellingPriceResolver;
import biz.craftline.server.feature.capability.*;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.businessstore.infra.entity.*;
import biz.craftline.server.feature.businessstore.infra.repository.*;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.ordermanagement.application.service.OrderCatalogPriceResolver;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BrandEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class CustomerCatalog {
    private final CapabilityEngine capabilities;
    private final SecurityContextService auth;
    private final CustomerRepository customers;
    private final StoreRepository stores;
    private final ProductsOfferedByStoreRepository products;
    private final ServicesOfferedByStoreRepository services;
    private final BusinessProductJpaRepository productMasters;
    private final BusinessServicesJpaRepository serviceMasters;
    private final OrderCatalogPriceResolver prices;
    private final ProductSellingPriceResolver sellingPrices;
    private final ProductLotRepository lots;
    private final OrderRepository orders;
    private final JdbcTemplate jdbc;
    private final biz.craftline.server.feature.ordermanagement.application.service.DeliveryRules deliveryRules;

    public record Key(Long storeId, String kind, Long id) {}
    public record Offer(Key key, String name, String description, String store, String address,
                        String currency, Double price, String location, Integer minutes,
                        boolean available, boolean saved, Long catalogId, String catalogName,
                        String seller, String thumbnailUrl, List<String> categories, List<String> brands,
                        boolean pickup, boolean delivery, boolean linked, String coverage, Double distanceKm,
                        boolean chooseEmployee, boolean addOnExtendsDuration,
                        Double deliveryFee, List<String> deliveryAreas, Double mrp, boolean prescriptionUpload,
                        List<String> searchNames) {}

    static List<String> categories(List<CategoryEntity> rows) {
        // Older catalogs predate the status field. Only explicitly inactive rows are hidden.
        return rows.stream().filter(row -> row.getStatus() == null || row.getStatus() == 1)
                .map(CategoryEntity::getName).filter(Objects::nonNull).map(String::strip)
                .filter(name -> !name.isEmpty()).distinct().sorted().toList();
    }

    private static List<String> brands(List<BrandEntity> rows, BrandEntity legacy) {
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (var brand : rows) {
            if (brand.getName() != null && !brand.getName().isBlank()) names.add(brand.getName().strip());
        }
        if (names.isEmpty() && legacy != null && legacy.getName() != null && !legacy.getName().isBlank())
            names.add(legacy.getName().strip());
        return List.copyOf(names);
    }
    public record Line(String name, int quantity, double unitPrice) {}
    public record Purchase(Long id, String store, LocalDateTime date, String status, String payment,
                           BigDecimal total, String currency, boolean pickup, boolean delivery, List<Line> lines, Long storeId) {}
    public record Seller(Long storeId, String store, String business, String address,
                         long ratingCount, Double averageRating, Integer myRating, boolean linked) {}
    public record Shop(List<Offer> offers, List<Purchase> purchases, List<Seller> sellers) {}
    public record Rating(Integer stars) {}

    private Seller seller(StoreEntity store, Long user, boolean linked) {
        return jdbc.queryForObject("""
                SELECT COUNT(*), AVG(stars), MAX(CASE WHEN user_id=? THEN stars END)
                FROM customer_seller_rating WHERE store_id=?
                """, (rs, n) -> new Seller(store.getId(), store.getStoreName(), store.getBusiness().getBusinessName(),
                store.getAddress(), rs.getLong(1), rs.getObject(2, Double.class), rs.getObject(3, Integer.class), linked),
                user, store.getId());
    }

    @Transactional
    public Seller rate(Long storeId, Rating rating) {
        if (rating.stars() == null || rating.stars() < 1 || rating.stars() > 5)
            throw new IllegalArgumentException("Choose one to five stars");
        var store = requireRatingStore(storeId);
        Long user = auth.getCurrentUserId();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM orders o JOIN customers c ON c.id=o.customer_id
                WHERE o.store_id=? AND c.user_id=? AND o.status IN ('COMPLETED','PICKUP_COMPLETED','DELIVERED')
                """, Integer.class, storeId, user);
        if (count == null || count == 0) throw new AccessDeniedException("Complete a purchase before rating this seller");
        jdbc.update("""
                INSERT INTO customer_seller_rating(store_id,user_id,stars) VALUES(?,?,?)
                ON CONFLICT (store_id, user_id) DO UPDATE SET stars=EXCLUDED.stars
                """, storeId, user, rating.stars());
        return seller(store, user, true);
    }
    public record Link(CustomerEntity customer, StoreEntity store) {}

    static boolean matches(CustomerEntity customer, StoreEntity store) {
        if (store.getBusiness() == null) return false;
        Long business = store.getBusiness().getId();
        if (customer.getBusinessId() != null && !customer.getBusinessId().equals(business)) return false;
        return customer.getStoreId() != null ? customer.getStoreId().equals(store.getId())
                : business != null && business.equals(customer.getBusinessId());
    }

    private boolean active(CustomerEntity customer, StoreEntity store) {
        return matches(customer, store) && (customer.getStatus() == 1 || customer.getStatus() == 2)
                && store.getStatus() == 1 && store.getBusiness().getStatus() == 1;
    }

    public Link requireLink(Long storeId) {
        if (storeId == null) throw new IllegalArgumentException("Choose a store");
        StoreEntity store = stores.findById(storeId).orElseThrow(() -> new AccessDeniedException("Store unavailable"));
        return customers.findByUserId(auth.getCurrentUserId()).stream().filter(c -> active(c, store))
                .map(c -> new Link(c, store)).findFirst().orElseThrow(() -> new AccessDeniedException("Store unavailable"));
    }

    public Link requireDeliveryCustomer(Long storeId, String address) {
        if (address == null || address.isBlank()) throw new IllegalArgumentException("Home delivery needs an address");
        if (storeId == null) throw new IllegalArgumentException("Choose a store");
        StoreEntity store = stores.findById(storeId).orElseThrow(() -> new AccessDeniedException("Store unavailable"));
        if (!activeStore(store)) throw new AccessDeniedException("Store unavailable");
        Long user = auth.getCurrentUserId();
        List<CustomerEntity> mine = customers.findByUserId(user);
        String phone = mine.stream().map(CustomerEntity::getPhone).filter(value -> value != null && !value.isBlank())
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Home delivery needs a customer phone number"));
        CustomerEntity linked = mine.stream().filter(c -> active(c, store)).findFirst().orElse(null);
        if (linked != null) {
            if (linked.getPhone() == null || linked.getPhone().isBlank()) {
                linked.setPhone(phone);
                customers.save(linked);
            }
            return new Link(linked, store);
        }
        CustomerEntity source = mine.stream().filter(c -> c.getStatus() == 1 || c.getStatus() == 2).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Store unavailable"));
        CustomerEntity created = CustomerEntity.builder()
                .storeId(store.getId())
                .businessId(store.getBusiness().getId())
                .userId(user)
                .firstName(source.getFirstName())
                .lastName(source.getLastName())
                .phone(phone)
                .address(address.strip())
                .status(1)
                .loyaltyPoints(0)
                .totalSpent(java.math.BigDecimal.ZERO)
                .build();
        return new Link(customers.save(created), store);
    }

    private StoreEntity requireRatingStore(Long storeId) {
        try {
            return requireLink(storeId).store();
        } catch (AccessDeniedException ex) {
            throw new AccessDeniedException("Complete a purchase before rating this seller");
        }
    }

    private boolean activeStore(StoreEntity store) {
        return store.getStatus() == 1 && store.getBusiness() != null && store.getBusiness().getStatus() == 1;
    }

    public boolean hasLink(Long storeId) {
        if (storeId == null) return false;
        StoreEntity store = stores.findById(storeId).orElse(null);
        return store != null && customers.findByUserId(auth.getCurrentUserId()).stream().anyMatch(c -> active(c, store));
    }

    /** Returns a store whose service is open to customers beyond its linked ones. */
    public StoreEntity requireDiscoverableService(Long storeId, Long serviceId) {
        if (storeId == null || serviceId == null) throw new AccessDeniedException("Store unavailable");
        StoreEntity store = stores.findById(storeId).filter(this::activeStore)
                .orElseThrow(() -> new AccessDeniedException("Store unavailable"));
        ServiceCoverage coverage = coverage(store, serviceId);
        if (coverage == null || !coverage.discoverable()) throw new AccessDeniedException("Store unavailable");
        List<CustomerEntity> mine = customers.findByUserId(auth.getCurrentUserId());
        if (mine.stream().anyMatch(c -> matches(c, store))
                || mine.stream().noneMatch(c -> c.getStatus() == 1 || c.getStatus() == 2))
            throw new AccessDeniedException("Store unavailable");
        return store;
    }

    /** Links a shopper to a store when the chosen service covers their search location. */
    public Link requireServiceCustomer(Long storeId, Long serviceId, ServiceCoverage.Search search) {
        if (hasLink(storeId)) return requireLink(storeId);
        StoreEntity store = requireDiscoverableService(storeId, serviceId);
        if (!coverage(store, serviceId).covers(search))
            throw new IllegalArgumentException("This service does not operate in your search location");
        Long user = auth.getCurrentUserId();
        List<CustomerEntity> mine = customers.findByUserId(user);
        CustomerEntity source = mine.stream().filter(c -> c.getStatus() == 1 || c.getStatus() == 2).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Store unavailable"));
        String phone = mine.stream().map(CustomerEntity::getPhone).filter(value -> value != null && !value.isBlank())
                .findFirst().orElse(null);
        CustomerEntity created = CustomerEntity.builder()
                .storeId(store.getId())
                .businessId(store.getBusiness().getId())
                .userId(user)
                .firstName(source.getFirstName())
                .lastName(source.getLastName())
                .phone(phone)
                .address(source.getAddress())
                .city(source.getCity())
                .state(source.getState())
                .zipCode(source.getZipCode())
                .country(source.getCountry())
                .status(1)
                .loyaltyPoints(0)
                .totalSpent(BigDecimal.ZERO)
                .build();
        return new Link(customers.save(created), store);
    }

    private ServiceCoverage coverage(StoreEntity store, Long serviceId) {
        return services.findById(serviceId)
                .filter(s -> s.getStatus() == 1 && store.getId().equals(s.getStoreId()) && s.getBusinessServiceId() != null)
                .flatMap(s -> serviceMasters.findById(s.getBusinessServiceId())
                        .filter(m -> m.getStatus() == 1 && store.getBusiness().getId().equals(m.getBusinessId()))
                        .map(m -> ServiceCoverage.effective(s.getCoverage(), m.getCoverage())))
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public Shop shop() {
        return shop(null);
    }

    @Transactional(readOnly = true)
    public Shop shop(ServiceCoverage.Search search) {
        Long user = auth.getCurrentUserId();
        Set<Key> saved = new HashSet<>(jdbc.query(
                "SELECT store_id,item_kind,offering_id FROM customer_wishlist WHERE user_id=?",
                (rs, i) -> new Key(rs.getLong(1), rs.getString(2), rs.getLong(3)), user));
        Map<Long, StoreEntity> linked = new LinkedHashMap<>();
        List<Purchase> history = new ArrayList<>();
        for (var customer : customers.findByUserId(user)) {
            for (var order : orders.findByCustomerId(customer.getId())) {
                var store = order.getStoreId() == null ? null : stores.findById(order.getStoreId()).orElse(null);
                var payment = order.getPaymentInfo();
                boolean pickup = order.isCustomerPickup() || "Customer pickup".equals(order.getNotes());
                boolean delivery = order.isCustomerDelivery() || "Customer delivery".equals(order.getNotes());
                history.add(new Purchase(order.getId(), store == null ? "Store" : store.getStoreName(),
                        order.getOrderDate(),
                        biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses.order(order.getStatus(), pickup),
                        payment == null ? null : biz.craftline.server.feature.paymentmanagement.application.PaymentStatuses.canonical(payment.getStatus()),
                        order.getTotalAmount(), order.getCurrencyCode(), pickup, delivery,
                        purchaseLines(order), order.getStoreId()));
            }
            List<StoreEntity> candidates = customer.getStoreId() != null
                    ? stores.findById(customer.getStoreId()).stream().toList()
                    : customer.getBusinessId() == null ? List.of() : stores.findByBusinessId(customer.getBusinessId());
            for (var store : candidates) if (active(customer, store)) linked.put(store.getId(), store);
        }
        history.sort(Comparator.comparing(Purchase::id).reversed());
        Map<Long, StoreEntity> visible = new LinkedHashMap<>(linked);
        List<StoreEntity> all = stores.findAll();
        for (var store : all) {
            if (activeStore(store) && capabilities.store(store.getId()).enabled(Capability.DELIVERY))
                visible.putIfAbsent(store.getId(), store);
        }
        List<Offer> offers = new ArrayList<>();
        for (var store : visible.values()) {
            var policy = capabilities.store(store.getId());
            boolean linkedStore = linked.containsKey(store.getId());
            boolean pickup = linkedStore && policy.enabled(Capability.PICKUP);
            boolean delivery = policy.enabled(Capability.DELIVERY);
            if (pickup || delivery) for (var p : products.findProductsByStoreId(store.getId()).orElse(List.of())) {
                Key key = new Key(store.getId(), "PRODUCT", p.getId());
                product(store, p, saved.contains(key), pickup, delivery, linkedStore,
                        policy.enabled(Capability.PRESCRIPTION_UPLOAD)).ifPresent(offers::add);
            }
            if (linkedStore) for (var s : services.findByStoreId(store.getId()).orElse(List.of())) {
                Key key = new Key(store.getId(), "SERVICE", s.getId());
                service(store, s, saved.contains(key), policy, true, search).ifPresent(offers::add);
            }
        }
        if (search != null && search.present()) {
            List<CustomerEntity> mine = customers.findByUserId(user);
            boolean shopper = mine.stream().anyMatch(c -> c.getStatus() == 1 || c.getStatus() == 2);
            if (shopper) for (var store : all) {
                if (linked.containsKey(store.getId()) || !activeStore(store)
                        || mine.stream().anyMatch(c -> matches(c, store))) continue;
                var policy = capabilities.store(store.getId());
                if (!policy.enabled(Capability.BOOKINGS)) continue;
                for (var s : services.findByStoreId(store.getId()).orElse(List.of())) {
                    service(store, s, false, policy, false, search).ifPresent(offer -> {
                        offers.add(offer);
                        visible.putIfAbsent(store.getId(), store);
                    });
                }
            }
        }
        return new Shop(offers, history, visible.values().stream()
                .map(store -> seller(store, user, linked.containsKey(store.getId()))).toList());
    }

    private Optional<Offer> product(StoreEntity store, StoreOfferedProductEntity p, boolean saved,
                                    boolean pickup, boolean delivery, boolean linked, boolean prescriptionUpload) {
        Long business = store.getBusiness().getId();
        if (p.getStatus() != 1 || !store.getId().equals(p.getStoreId()) || !business.equals(p.getBusinessId())
                || p.getBusinessProductId() == null) return Optional.empty();
        var rule = deliveryRules.read(store.getId());
        return productMasters.findById(p.getBusinessProductId())
                .filter(m -> m.getStatus() == 1 && business.equals(m.getBusinessId())).map(m -> {
                    Double price = prices.resolvePreviewUnitPrice(store.getId(),
                            OrderItem.builder().itemType(1L).itemIId(p.getId()).build()).orElse(null);
                    boolean tracked = lots.existsByProductId(p.getId());
                    boolean stock = !tracked || !lots.findAvailableLotsInFefoOrder(store.getId(), p.getId(), Pageable.unpaged()).isEmpty();
                    return new Offer(new Key(store.getId(), "PRODUCT", p.getId()),
                            title(p.getAliasName(), m.getName()), title(p.getDescription(), m.getDescription()), store.getStoreName(), store.getAddress(),
                            StoreCurrency.code(store.getCountryCode()), price, "STORE", null,
                            price != null && price > 0 && stock, saved, m.getId(), m.getName(),
                            store.getBusiness().getBusinessName(), title(p.getThumbnailUrl(), m.getThumbnailUrl()),
                            categories(m.getCategories()), brands(m.getBrands(), m.getBrand()), pickup, delivery, linked, null, null, false, false,
                            rule.fee().doubleValue(), rule.areas(), productMrp(p, m), prescriptionUpload,
                            biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.orEmpty(m.getSearchNames()));
                });
    }

    private Optional<Offer> service(StoreEntity store, StoreOfferedServiceEntity s, boolean saved,
                                    CapabilityEngine.Policy policy, boolean linked, ServiceCoverage.Search search) {
        if (!policy.enabled(Capability.BOOKINGS)) return Optional.empty();
        boolean home = policy.enabled(Capability.HOME_VISITS);
        if (!home && "HOME".equals(s.getVisitLocation())) return Optional.empty();
        String visit = catalogVisit(s.getVisitLocation(), home);
        Long business = store.getBusiness().getId();
        if (s.getStatus() != 1 || !store.getId().equals(s.getStoreId()) || !business.equals(s.getBusinessId())
                || s.getBusinessServiceId() == null) return Optional.empty();
        return serviceMasters.findById(s.getBusinessServiceId())
                .filter(m -> m.getStatus() == 1 && business.equals(m.getBusinessId()))
                .filter(m -> {
                    if (linked) return true;
                    ServiceCoverage coverage = ServiceCoverage.effective(s.getCoverage(), m.getCoverage());
                    return coverage != null && coverage.covers(search);
                }).map(m -> {
                    ServiceCoverage coverage = ServiceCoverage.effective(s.getCoverage(), m.getCoverage());
                    Double distance = coverage == null ? null : coverage.distanceKm(search);
                    Double price = prices.resolvePreviewUnitPrice(store.getId(),
                            OrderItem.builder().itemType(3L).itemIId(s.getId()).build()).orElse(null);
                    int minutes = m.getDuration() == null || m.getDuration() < 1 || m.getDuration() > 540
                            ? 0 : m.getDuration().intValue();
                    return new Offer(new Key(store.getId(), "SERVICE", s.getId()),
                            title(s.getAliasName(), m.getServiceName()), title(s.getDescription(), m.getDescription()), store.getStoreName(),
                            store.getAddress(), StoreCurrency.code(store.getCountryCode()), price,
                            visit, minutes,
                            minutes > 0 && policy.allowsDuration(minutes) && price != null && price > 0, saved, m.getId(), m.getServiceName(),
                            store.getBusiness().getBusinessName(), title(s.getThumbnailUrl(), m.getThumbnailUrl()),
                            categories(m.getCategories()), brands(m.getBrands(), null),
                            false, false, linked, coverageLabel(coverage),
                            distance == null ? null : Math.round(distance * 10) / 10.0,
                            Boolean.TRUE.equals(store.getCustomerMayChooseEmployee()),
                            policy.enabled(Capability.ADD_ON_EXTENDS_DURATION), 0.0, List.of(),
                            m.getMrp() == null ? null : m.getMrp().doubleValue(), false,
                            biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.orEmpty(m.getSearchNames()));
                });
    }

    static String coverageLabel(ServiceCoverage coverage) {
        if (coverage == null || !coverage.discoverable()) return null;
        return switch (coverage.mode()) {
            case ServiceCoverage.CITY -> coverage.city();
            case ServiceCoverage.AREA -> String.join(", ", coverage.areas());
            default -> "Within " + BigDecimal.valueOf(coverage.radiusKm()).stripTrailingZeros().toPlainString() + " km";
        };
    }

    static String catalogVisit(String visitLocation, boolean homeVisits) {
        String location = visitLocation == null || visitLocation.isBlank() ? "STORE" : visitLocation;
        if (!homeVisits && "BOTH".equals(location)) return "STORE";
        return location;
    }

    private String title(String alias, String fallback) {
        return alias == null || alias.isBlank() ? fallback : alias;
    }

    private Double productMrp(StoreOfferedProductEntity offering, biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity master) {
        Double catalog = master.getMrp() == null ? null : master.getMrp().doubleValue();
        var price = sellingPrices.resolve(offering.getStoreId(), offering.getId(), offering.getBusinessProductId()).orElse(null);
        if (price != null && Item.ProductLot.getType().equals(price.getItemType()) && price.getItemId() != null) {
            return lots.findById(price.getItemId()).map(lot -> lot.getMrp() != null ? lot.getMrp() : catalog).orElse(catalog);
        }
        return catalog;
    }

    public Offer requireOffer(StoreEntity store, String kind, Long id) {
        if (id == null) throw new IllegalArgumentException("Select an item");
        var policy = capabilities.store(store.getId());
        Optional<Offer> offer = "PRODUCT".equals(kind)
                ? products.findById(id).flatMap(p -> product(store, p, false, policy.enabled(Capability.PICKUP),
                        policy.enabled(Capability.DELIVERY), true, policy.enabled(Capability.PRESCRIPTION_UPLOAD)))
                : "SERVICE".equals(kind) ? services.findById(id).flatMap(s -> service(store, s, false, policy, true, null)) : Optional.empty();
        return offer.orElseThrow(() -> new IllegalArgumentException("Item unavailable at this store"));
    }

    @Transactional
    public boolean wishlist(Key key, boolean save) {
        var link = requireLink(key.storeId());
        requireOffer(link.store(), key.kind(), key.id());
        Long user = auth.getCurrentUserId();
        if (save) {
            jdbc.update("INSERT INTO customer_wishlist (user_id,store_id,item_kind,offering_id) VALUES (?,?,?,?) "
                    + "ON CONFLICT (user_id, store_id, item_kind, offering_id) DO NOTHING", user, key.storeId(), key.kind(), key.id());
        } else {
            jdbc.update("DELETE FROM customer_wishlist WHERE user_id=? AND store_id=? AND item_kind=? AND offering_id=?",
                    user, key.storeId(), key.kind(), key.id());
        }
        return save;
    }

    private List<Line> purchaseLines(biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity order) {
        var lines = new ArrayList<>(order.getItems().stream()
                .map(i -> new Line(i.getItemName(), i.getQuantity(), i.getPrice())).toList());
        if (order.getDeliveryFee() != null && order.getDeliveryFee().signum() > 0)
            lines.add(new Line("Delivery fee", 1, order.getDeliveryFee().doubleValue()));
        return lines;
    }
}
