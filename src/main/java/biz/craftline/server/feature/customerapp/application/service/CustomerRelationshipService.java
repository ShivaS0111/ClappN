package biz.craftline.server.feature.customerapp.application.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.config.security.UserScopeResolver;
import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.couponmanagement.domain.model.Promotion;
import biz.craftline.server.feature.couponmanagement.domain.model.PromotionTarget;
import biz.craftline.server.feature.couponmanagement.domain.model.PromotionTargetType;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionEntity;
import biz.craftline.server.feature.couponmanagement.infra.repository.PromotionRepository;
import biz.craftline.server.feature.customermanagement.infra.entity.CustomerEntity;
import biz.craftline.server.feature.customermanagement.infra.repository.CustomerRepository;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.infra.entity.BookingDetailsEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.BookingDetailsRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderRepository;
import biz.craftline.server.feature.paymentmanagement.application.PaymentStatuses;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Orders, benefits, coupons, ratings and chat between one customer and the stores they use. */
@Service
@RequiredArgsConstructor
public class CustomerRelationshipService {
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ASSIGN = "coupon.assign";

    private final SecurityContextService auth;
    private final UserScopeResolver scopes;
    private final CustomerCatalog catalog;
    private final CustomerRepository customers;
    private final StoreRepository stores;
    private final OrderRepository orders;
    private final BookingDetailsRepository bookings;
    private final PromotionRepository promotions;
    private final PromotionService promotionService;
    private final JdbcTemplate jdbc;
    private final RelationshipActivity activity;

    public record Profile(Long id, String name, String email, String phone, String address, int status,
                          int loyaltyPoints, LocalDateTime joinedAt, boolean hasLogin) {}
    public record Place(Long storeId, String store, Long businessId, String business, String address,
                        String currency, Long customerId, boolean canMessage, boolean canIssueCoupon,
                        boolean canAssignCoupon) {}
    public record Line(Long itemType, Long itemId, String name, int quantity, double unitPrice, BigDecimal discount) {}
    public record OrderRow(Long id, Long storeId, LocalDateTime date, String status, String payment,
                           String paymentMethod, BigDecimal total, BigDecimal discount, String couponCode,
                           String currency, String fulfilment, List<Line> lines,
                           RelationshipActivity.Payment paymentInfo) {}
    public record Coupon(Long id, Long storeId, String name, String code, String benefitType, BigDecimal value,
                         BigDecimal minCart, BigDecimal maxDiscount, LocalDateTime endsAt, String status,
                         long used, Integer limit) {}
    public record Rating(Long storeId, String kind, Long targetId, String target, int stars, String comment,
                         LocalDateTime at) {}
    public record Message(Long id, Long storeId, String sender, String body, LocalDateTime at, boolean read) {}
    public record ReadInput(Long storeId, Long upTo) {}
    public record Unread(Long customerId, Long storeId, long count) {}
    public record Overview(Profile customer, List<Place> places, List<OrderRow> orders,
                           List<RelationshipActivity.Booking> bookings,
                           List<RelationshipActivity.Subscription> subscriptions,
                           List<Coupon> coupons, List<Rating> ratings, List<Message> messages) {}

    public record CouponInput(Long storeId, String name, String benefitType, BigDecimal value,
                              BigDecimal minCart, BigDecimal maxDiscount, Integer uses, Integer validDays) {}
    public record Offer(Long id, String name, String code, String benefitType, BigDecimal value,
                        String applicationLevel, BigDecimal minCart, BigDecimal maxDiscount, LocalDateTime endsAt,
                        String status, int maxUses, boolean assigned) {}
    public record AssignInput(Long storeId, Long promotionId, Integer uses, Integer validDays) {}
    public record MessageInput(Long storeId, String body) {}
    public record RatingInput(String kind, Long targetId, Integer stars, String comment) {}

    private record Link(CustomerEntity customer, StoreEntity store) {}

    @Transactional(readOnly = true)
    public Overview forVendor(Long customerId) {
        Map<Long, UserScopeContext> access = vendorAccess();
        CustomerEntity customer = vendorCustomer(customerId, access);
        return overview(customer, vendorLinks(customer, access), access);
    }

    @Transactional(readOnly = true)
    public Overview forCustomer(Long storeId) {
        var link = catalog.requireLink(storeId);
        Long user = auth.getCurrentUserId();
        List<Link> links = customers.findByUserId(user).stream()
                .filter(c -> CustomerCatalog.matches(c, link.store()))
                .map(c -> new Link(c, link.store())).toList();
        return overview(link.customer(), links, null);
    }

    @Transactional
    public Coupon issueCoupon(Long customerId, CouponInput input) {
        Map<Long, UserScopeContext> access = vendorAccess();
        Link link = vendorLink(vendorCustomer(customerId, access), input.storeId(), access, "coupon.create");
        if (!canIssue(scopeFor(access, input.storeId()), link.store()))
            throw new AccessDeniedException("Switch to this business to issue its coupons");
        if (input.name() == null || input.name().isBlank() || input.name().strip().length() > 120)
            throw new IllegalArgumentException("Enter a coupon name of up to 120 characters");
        int uses = input.uses() == null ? 1 : input.uses();
        if (uses < 1 || uses > 100) throw new IllegalArgumentException("Uses must be between 1 and 100");
        if (input.validDays() != null && (input.validDays() < 1 || input.validDays() > 365))
            throw new IllegalArgumentException("Validity must be between 1 and 365 days");
        if (negative(input.minCart()) || negative(input.maxDiscount()))
            throw new IllegalArgumentException("Amounts cannot be negative");

        Long businessId = link.store().getBusiness().getId();
        PromotionTarget target = new PromotionTarget();
        target.setTargetType(PromotionTargetType.CUSTOMER.name());
        target.setTargetId(link.customer().getId());
        Promotion promotion = new Promotion();
        promotion.setName(input.name().strip());
        promotion.setCode(newCode(businessId));
        promotion.setBenefitType(input.benefitType());
        promotion.setApplicationLevel("CART");
        promotion.setBenefitValue(input.value());
        promotion.setBusinessId(businessId);
        promotion.setStoreId(link.store().getId());
        promotion.setMinCartAmount(input.minCart());
        promotion.setMaxDiscountAmount(input.maxDiscount());
        promotion.setMaxGlobalRedemptions(uses);
        promotion.setEndAt(input.validDays() == null ? null : LocalDateTime.now().plusDays(input.validDays()));
        promotion.setStatus("ACTIVE");
        promotion.setTargets(List.of(target));
        Promotion saved = promotionService.create(promotion);
        return coupon(promotions.findById(saved.getId()).orElseThrow());
    }

    /** Coupons and promotions that can be given to this customer at one store. */
    @Transactional(readOnly = true)
    public List<Offer> assignableOffers(Long customerId, Long storeId) {
        Map<Long, UserScopeContext> access = vendorAccess();
        Link link = assignLink(customerId, storeId, access);
        UserScopeContext scope = scopeFor(access, storeId);
        List<PromotionEntity> all = promotions.findByBusinessId(link.store().getBusiness().getId());
        return all.stream().filter(p -> assignable(p, link.store(), scope))
                .sorted(Comparator.comparing(PromotionEntity::getId).reversed())
                .map(p -> new Offer(p.getId(), p.getName(), p.getCode(), p.getBenefitType(), p.getBenefitValue(),
                        p.getApplicationLevel(), p.getMinCartAmount(), p.getMaxDiscountAmount(), p.getEndAt(),
                        p.getStatus(), maxUses(p), assigned(all, p, link)))
                .toList();
    }

    /** Gives the customer a personal copy of an existing promotion, leaving the original unchanged. */
    @Transactional
    public Coupon assignCoupon(Long customerId, AssignInput input) {
        Map<Long, UserScopeContext> access = vendorAccess();
        Link link = assignLink(customerId, input.storeId(), access);
        UserScopeContext scope = scopeFor(access, input.storeId());
        Long businessId = link.store().getBusiness().getId();
        PromotionEntity source = input.promotionId() == null ? null
                : promotions.findByIdForUpdate(input.promotionId()).orElse(null);
        if (source == null || !businessId.equals(source.getBusinessId()) || !assignable(source, link.store(), scope))
            throw new IllegalArgumentException("This coupon or promotion is not available for this store");
        if (assigned(promotions.findByBusinessId(businessId), source, link))
            throw new IllegalArgumentException("This customer already has this coupon or promotion at this store");
        int uses = input.uses() == null ? 1 : input.uses();
        int limit = maxUses(source);
        if (uses < 1 || uses > limit) throw new IllegalArgumentException("Uses must be between 1 and " + limit);
        if (input.validDays() != null && (input.validDays() < 1 || input.validDays() > 365))
            throw new IllegalArgumentException("Validity must be between 1 and 365 days");

        LocalDateTime endsAt = source.getEndAt();
        if (input.validDays() != null) {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime from = source.getStartAt() != null && source.getStartAt().isAfter(now) ? source.getStartAt() : now;
            LocalDateTime chosen = from.plusDays(input.validDays());
            if (endsAt == null || chosen.isBefore(endsAt)) endsAt = chosen;
        }
        List<PromotionTarget> targets = new ArrayList<>();
        for (var t : source.getTargets()) {
            if (PromotionTargetType.STORE.name().equals(t.getTargetType())) continue;
            targets.add(target(t.getTargetType(), t.getTargetId()));
        }
        targets.add(target(PromotionTargetType.CUSTOMER.name(), link.customer().getId()));

        Promotion copy = new Promotion();
        copy.setName(source.getName());
        copy.setCode(source.getCode() == null || source.getCode().isBlank() ? null : newCode(businessId));
        copy.setBenefitType(source.getBenefitType());
        copy.setApplicationLevel(source.getApplicationLevel());
        copy.setBenefitValue(source.getBenefitValue());
        copy.setBusinessId(businessId);
        copy.setStoreId(link.store().getId());
        copy.setMinCartAmount(source.getMinCartAmount());
        copy.setMaxDiscountAmount(source.getMaxDiscountAmount());
        copy.setMaxGlobalRedemptions(uses);
        copy.setStartAt(source.getStartAt());
        copy.setEndAt(endsAt);
        copy.setPriority(source.getPriority());
        copy.setStatus("ACTIVE");
        copy.setTargets(targets);
        Promotion saved = promotionService.create(copy);
        return coupon(promotions.findById(saved.getId()).orElseThrow());
    }

    private Link assignLink(Long customerId, Long storeId, Map<Long, UserScopeContext> access) {
        Link link = vendorLink(vendorCustomer(customerId, access), storeId, access, ASSIGN);
        if (!can(ASSIGN, scopeFor(access, storeId), link.store()))
            throw new AccessDeniedException("Switch to this business to assign its coupons");
        return link;
    }

    private static boolean assignable(PromotionEntity p, StoreEntity store, UserScopeContext scope) {
        boolean status = "ACTIVE".equals(p.getStatus())
                || ("DRAFT".equals(p.getStatus()) && scope.hasPermission("coupon.update"));
        if (!status) return false;
        if (p.getStoreId() != null && !p.getStoreId().equals(store.getId())) return false;
        if (p.getEndAt() != null && LocalDateTime.now().isAfter(p.getEndAt())) return false;
        long used = p.getUsageStats() == null || p.getUsageStats().getRedemptionCount() == null
                ? 0 : p.getUsageStats().getRedemptionCount();
        if (p.getMaxGlobalRedemptions() != null && used >= p.getMaxGlobalRedemptions()) return false;
        Set<Long> storeTargets = new HashSet<>();
        Set<Long> businessTargets = new HashSet<>();
        for (var t : p.getTargets()) {
            String type = t.getTargetType();
            if (PromotionTargetType.CUSTOMER.name().equals(type) || PromotionTargetType.USER.name().equals(type))
                return false;
            if (PromotionTargetType.STORE.name().equals(type)) storeTargets.add(t.getTargetId());
            if (PromotionTargetType.BUSINESS.name().equals(type)) businessTargets.add(t.getTargetId());
        }
        return (storeTargets.isEmpty() || storeTargets.contains(store.getId()))
                && (businessTargets.isEmpty() || businessTargets.contains(store.getBusiness().getId()));
    }

    private static boolean assigned(List<PromotionEntity> all, PromotionEntity source, Link link) {
        return all.stream().anyMatch(p -> link.store().getId().equals(p.getStoreId())
                && Objects.equals(p.getName(), source.getName())
                && Objects.equals(p.getBenefitType(), source.getBenefitType())
                && Objects.equals(p.getApplicationLevel(), source.getApplicationLevel())
                && p.getBenefitValue().compareTo(source.getBenefitValue()) == 0
                && p.getTargets().stream().anyMatch(t -> PromotionTargetType.CUSTOMER.name().equals(t.getTargetType())
                        && link.customer().getId().equals(t.getTargetId()))
                && "ACTIVE".equals(coupon(p).status()));
    }

    private static int maxUses(PromotionEntity p) {
        return p.getMaxPerUser() != null && p.getMaxPerUser() > 0 ? Math.min(100, p.getMaxPerUser()) : 100;
    }

    private static PromotionTarget target(String type, Long id) {
        PromotionTarget target = new PromotionTarget();
        target.setTargetType(type);
        target.setTargetId(id);
        return target;
    }

    @Transactional
    public Message vendorMessage(Long customerId, MessageInput input) {
        Map<Long, UserScopeContext> access = vendorAccess();
        Link link = vendorLink(vendorCustomer(customerId, access), input.storeId(), access, "customer.update");
        return post(link.customer().getId(), link.store().getId(), "STORE", input.body());
    }

    @Transactional
    public Message customerMessage(Long storeId, MessageInput input) {
        var link = catalog.requireLink(storeId);
        return post(link.customer().getId(), storeId, "CUSTOMER", input.body());
    }

    @Transactional
    public int vendorRead(Long customerId, ReadInput input) {
        Map<Long, UserScopeContext> access = vendorAccess();
        CustomerEntity customer = vendorCustomer(customerId, access);
        List<Long> ids = vendorLinks(customer, access).stream()
                .filter(l -> l.store().getId().equals(input.storeId())).map(l -> l.customer().getId()).toList();
        if (ids.isEmpty()) throw new AccessDeniedException("Customer is not linked to this store");
        return markRead(ids, input.storeId(), "CUSTOMER", input.upTo());
    }

    @Transactional
    public int customerRead(Long storeId, ReadInput input) {
        var link = catalog.requireLink(storeId);
        List<Long> ids = customers.findByUserId(auth.getCurrentUserId()).stream()
                .filter(c -> CustomerCatalog.matches(c, link.store())).map(CustomerEntity::getId).toList();
        return markRead(ids, storeId, "STORE", input.upTo());
    }

    @Transactional(readOnly = true)
    public List<Unread> vendorUnread() {
        Map<Long, UserScopeContext> access = vendorAccess();
        String sql = "SELECT customer_id,store_id,COUNT(*) FROM customer_message WHERE sender='CUSTOMER' AND read_at IS NULL";
        if (access.containsKey(null)) return unread(sql + " GROUP BY customer_id,store_id");
        return unread(sql + " AND store_id IN (" + placeholders(access.size()) + ") GROUP BY customer_id,store_id",
                access.keySet().toArray());
    }

    @Transactional(readOnly = true)
    public List<Unread> customerUnread() {
        Long user = auth.getCurrentUserId();
        if (user == null) throw new AccessDeniedException("Sign in to read messages");
        return unread("""
                SELECT m.customer_id,m.store_id,COUNT(*) FROM customer_message m JOIN customers c ON c.id=m.customer_id
                WHERE c.user_id=? AND m.sender='STORE' AND m.read_at IS NULL GROUP BY m.customer_id,m.store_id
                """, user);
    }

    private List<Unread> unread(String sql, Object... args) {
        return jdbc.query(sql, (rs, i) -> new Unread(rs.getLong(1), rs.getLong(2), rs.getLong(3)), args);
    }

    private int markRead(List<Long> customerIds, Long storeId, String sender, Long upTo) {
        if (upTo == null) throw new IllegalArgumentException("Choose the messages to mark as read");
        if (customerIds.isEmpty()) return 0;
        List<Object> args = new ArrayList<>(List.of(LocalDateTime.now(), storeId, sender, upTo));
        args.addAll(customerIds);
        return jdbc.update("UPDATE customer_message SET read_at=? WHERE store_id=? AND sender=? AND id<=?"
                + " AND read_at IS NULL AND customer_id IN (" + placeholders(customerIds.size()) + ")", args.toArray());
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }

    @Transactional
    public Rating rate(Long storeId, RatingInput input) {
        if (input.stars() == null || input.stars() < 1 || input.stars() > 5)
            throw new IllegalArgumentException("Choose one to five stars");
        String kind = input.kind() == null ? "" : input.kind().strip().toUpperCase(Locale.ROOT);
        if (input.targetId() == null) throw new IllegalArgumentException("Choose what to rate");
        String comment = input.comment() == null || input.comment().isBlank() ? null : input.comment().strip();
        if (comment != null && comment.length() > 1000)
            throw new IllegalArgumentException("Comments can be up to 1000 characters");
        var link = catalog.requireLink(storeId);
        String target = null;
        for (CustomerEntity customer : customers.findByUserId(auth.getCurrentUserId())) {
            if (!CustomerCatalog.matches(customer, link.store())) continue;
            for (OrderEntity order : orders.findByCustomerId(customer.getId())) {
                if (!storeId.equals(order.getStoreId())
                        || !LifecycleStatuses.isSettledSale(order.getStatus(), order.isCustomerPickup())) continue;
                if ("DELIVERY".equals(kind)) {
                    if (order.getId().equals(input.targetId()) && order.getDeliveryInfo() != null)
                        target = "Delivery #" + order.getId();
                    continue;
                }
                for (OrderItemEntity item : order.getItems()) {
                    if (kind.equals(kindOf(item.getItemType())) && item.getItemId().equals(input.targetId()))
                        target = itemName(item);
                }
            }
        }
        if (target == null) throw new AccessDeniedException("You can rate items from completed orders");
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("""
                INSERT INTO customer_rating(customer_id,store_id,kind,target_id,target_name,stars,comment,updated_at)
                VALUES(?,?,?,?,?,?,?,?)
                ON CONFLICT (customer_id, store_id, kind, target_id) DO UPDATE SET target_name=EXCLUDED.target_name, stars=EXCLUDED.stars,
                    comment=EXCLUDED.comment, updated_at=EXCLUDED.updated_at
                """, link.customer().getId(), storeId, kind, input.targetId(), target, input.stars(), comment, now);
        return new Rating(storeId, kind, input.targetId(), target, input.stars(), comment, now);
    }

    private static boolean canIssue(UserScopeContext scope, StoreEntity store) {
        return can("coupon.create", scope, store);
    }

    private static boolean can(String permission, UserScopeContext scope, StoreEntity store) {
        UserScopeContext actor = UserScopeContextHolder.get();
        return scope.hasPermission(permission) && actor.hasPermission(permission)
                && actor.canAccessStore(store.getId()) && actor.canAccessBusiness(store.getBusiness().getId());
    }

    static String kindOf(Long itemType) {
        if (itemType == null) return "";
        return switch (itemType.intValue()) {
            case 1 -> "PRODUCT";
            case 3 -> "SERVICE";
            case 4 -> "PACKAGE";
            default -> "";
        };
    }

    /** Stores the signed-in staff member may inspect, keyed by store, across every business membership. */
    private Map<Long, UserScopeContext> vendorAccess() {
        UserScopeContext actor = UserScopeContextHolder.get();
        if (actor == null) throw new AccessDeniedException("Authenticated workspace context is required");
        Map<Long, UserScopeContext> access = new HashMap<>();
        if (actor.isUnrestricted()) {
            access.put(null, actor);
            return access;
        }
        for (Long businessId : actor.getAccessibleBusinessIds()) {
            UserScopeContext scope = businessId.equals(actor.getActiveBusinessId())
                    ? actor : scopes.resolve(actor.getEmail(), null, businessId);
            boolean staff = scope.getRoles().stream().anyMatch(r -> !"CUSTOMER".equalsIgnoreCase(r) && !"GUEST".equalsIgnoreCase(r));
            if (!staff || !scope.hasPermission("customer.read") || !scope.hasPermission("order.read")) continue;
            for (Long storeId : scope.getWorkspaceStoreIds()) access.put(storeId, scope);
        }
        if (access.isEmpty()) throw new AccessDeniedException("Customer and order access is required");
        return access;
    }

    private static UserScopeContext scopeFor(Map<Long, UserScopeContext> access, Long storeId) {
        return access.containsKey(null) ? access.get(null) : access.get(storeId);
    }

    private CustomerEntity vendorCustomer(Long customerId, Map<Long, UserScopeContext> access) {
        CustomerEntity customer = customers.findById(customerId)
                .orElseThrow(() -> new AccessDeniedException("Customer unavailable"));
        if (candidateStores(customer).stream().noneMatch(s -> scopeFor(access, s.getId()) != null))
            throw new AccessDeniedException("Customer unavailable");
        return customer;
    }

    private List<StoreEntity> candidateStores(CustomerEntity customer) {
        List<StoreEntity> candidates = customer.getStoreId() != null
                ? stores.findById(customer.getStoreId()).stream().toList()
                : customer.getBusinessId() == null ? List.of() : stores.findByBusinessId(customer.getBusinessId());
        return candidates.stream().filter(s -> CustomerCatalog.matches(customer, s)).toList();
    }

    private List<Link> vendorLinks(CustomerEntity customer, Map<Long, UserScopeContext> access) {
        List<CustomerEntity> records = customer.getUserId() == null ? List.of(customer)
                : customers.findByUserId(customer.getUserId());
        List<Link> links = new ArrayList<>();
        for (CustomerEntity record : records) {
            for (StoreEntity store : candidateStores(record)) {
                if (scopeFor(access, store.getId()) != null) links.add(new Link(record, store));
            }
        }
        // Prefer the active record the customer app uses for the same store.
        links.sort(Comparator.comparing(l -> l.customer().getStatus() == 1 || l.customer().getStatus() == 2 ? 0 : 1));
        return links;
    }

    private Link vendorLink(CustomerEntity customer, Long storeId, Map<Long, UserScopeContext> access, String permission) {
        UserScopeContext scope = storeId == null ? null : scopeFor(access, storeId);
        if (scope == null || !scope.hasPermission(permission))
            throw new AccessDeniedException("Action is not permitted for this store");
        return vendorLinks(customer, access).stream().filter(l -> storeId.equals(l.store().getId()))
                .findFirst().orElseThrow(() -> new AccessDeniedException("Customer is not linked to this store"));
    }

    private Overview overview(CustomerEntity customer, List<Link> links, Map<Long, UserScopeContext> access) {
        Map<Long, Place> places = new LinkedHashMap<>();
        Map<Long, Set<Long>> storesByCustomer = new LinkedHashMap<>();
        for (Link link : links) {
            StoreEntity store = link.store();
            storesByCustomer.computeIfAbsent(link.customer().getId(), k -> new HashSet<>()).add(store.getId());
            UserScopeContext scope = access == null ? null : scopeFor(access, store.getId());
            places.putIfAbsent(store.getId(), new Place(store.getId(), store.getStoreName(),
                    store.getBusiness().getId(), store.getBusiness().getBusinessName(), store.getAddress(),
                    StoreCurrency.code(store.getCountryCode()), link.customer().getId(),
                    scope == null || scope.hasPermission("customer.update"),
                    scope != null && canIssue(scope, store),
                    scope != null && can(ASSIGN, scope, store)));
        }
        if (access == null) {
            // The customer's own writes use the primary link.
            places.replaceAll((id, p) -> new Place(p.storeId(), p.store(), p.businessId(), p.business(), p.address(),
                    p.currency(), customer.getId(), p.canMessage(), false, false));
        }

        List<OrderEntity> orderEntities = new ArrayList<>();
        List<BookingDetailsEntity> bookingEntities = new ArrayList<>();
        List<Rating> ratings = new ArrayList<>();
        List<Message> messages = new ArrayList<>();
        for (var entry : storesByCustomer.entrySet()) {
            Long id = entry.getKey();
            Set<Long> allowed = entry.getValue();
            for (OrderEntity order : orders.findByCustomerId(id)) {
                if (allowed.contains(order.getStoreId())) orderEntities.add(order);
            }
            for (var booking : bookings.findByCustomerId(id)) {
                if (allowed.contains(booking.getStoreId())) bookingEntities.add(booking);
            }
            jdbc.query("""
                    SELECT store_id,kind,target_id,target_name,stars,comment,updated_at
                    FROM customer_rating WHERE customer_id=?
                    """, rs -> {
                if (allowed.contains(rs.getLong(1))) ratings.add(new Rating(rs.getLong(1), rs.getString(2),
                        rs.getLong(3), rs.getString(4), rs.getInt(5), rs.getString(6),
                        rs.getObject(7, LocalDateTime.class)));
            }, id);
            jdbc.query("""
                    SELECT id,store_id,sender,body,created_at,read_at FROM customer_message WHERE customer_id=? ORDER BY id
                    """, rs -> {
                if (allowed.contains(rs.getLong(2))) messages.add(new Message(rs.getLong(1), rs.getLong(2),
                        rs.getString(3), rs.getString(4), rs.getObject(5, LocalDateTime.class), rs.getObject(6) != null));
            }, id);
        }
        if (customer.getUserId() != null) {
            jdbc.query("SELECT store_id,stars,updated_at FROM customer_seller_rating WHERE user_id=?", rs -> {
                Place place = places.get(rs.getLong(1));
                if (place != null) ratings.add(new Rating(place.storeId(), "STORE", place.storeId(), place.store(),
                        rs.getInt(2), null, rs.getTimestamp(3).toLocalDateTime()));
            }, customer.getUserId());
        }

        List<Coupon> coupons = new ArrayList<>();
        Set<Long> businesses = places.values().stream().map(Place::businessId).collect(Collectors.toSet());
        for (Long businessId : businesses) {
            for (PromotionEntity promotion : promotions.findByBusinessId(businessId)) {
                Long storeId = promotion.getStoreId();
                if (storeId == null || !places.containsKey(storeId)) continue;
                if (access != null) {
                    UserScopeContext scope = scopeFor(access, storeId);
                    if (!scope.hasPermission("coupon.read") && !scope.hasPermission(ASSIGN)) continue;
                }
                boolean mine = promotion.getTargets().stream().anyMatch(t ->
                        PromotionTargetType.CUSTOMER.name().equals(t.getTargetType())
                                && storesByCustomer.getOrDefault(t.getTargetId(), Set.of()).contains(storeId));
                if (mine) coupons.add(coupon(promotion));
            }
        }

        Map<Long, RelationshipActivity.Payment> payments = activity.payments(orderEntities);
        List<OrderRow> orderRows = new ArrayList<>();
        for (OrderEntity order : orderEntities) orderRows.add(orderRow(order, payments.get(order.getId())));
        Map<Long, Set<Long>> subscribed = new LinkedHashMap<>();
        storesByCustomer.forEach((id, allowed) -> {
            Set<Long> visible = allowed.stream()
                    .filter(storeId -> access == null || scopeFor(access, storeId).hasPermission("subscription.read"))
                    .collect(Collectors.toSet());
            if (!visible.isEmpty()) subscribed.put(id, visible);
        });
        orderRows.sort(Comparator.comparing(OrderRow::date).thenComparing(OrderRow::id).reversed());
        coupons.sort(Comparator.comparing(Coupon::id).reversed());
        ratings.sort(Comparator.comparing(Rating::at).reversed());
        messages.sort(Comparator.comparing(Message::id));
        return new Overview(profile(customer), List.copyOf(places.values()), orderRows,
                activity.bookings(bookingEntities, orderEntities),
                subscribed.isEmpty() && access != null ? null : activity.subscriptions(subscribed, customer.getUserId()),
                coupons, ratings, messages);
    }

    private static Profile profile(CustomerEntity c) {
        return new Profile(c.getId(), join(" ", c.getFirstName(), c.getLastName()), c.getEmail(), c.getPhone(),
                join(", ", c.getAddress(), c.getCity(), c.getState(), c.getZipCode()), c.getStatus(),
                c.getLoyaltyPoints(), c.getJoinDate() != null ? c.getJoinDate() : c.getCreatedAt(),
                c.getUserId() != null);
    }

    private static OrderRow orderRow(OrderEntity order, RelationshipActivity.Payment paymentInfo) {
        boolean pickup = order.isCustomerPickup() || "Customer pickup".equals(order.getNotes());
        var payment = order.getPaymentInfo();
        String fulfilment = pickup ? "PICKUP" : order.getDeliveryInfo() != null ? "DELIVERY" : "STORE";
        List<Line> lines = order.getItems().stream().map(item -> new Line(item.getItemType(), item.getItemId(),
                itemName(item), item.getQuantity(), item.getPrice(),
                BigDecimal.valueOf(item.getDiscountAmount() == null ? 0 : item.getDiscountAmount())
                        .add(item.getBillDiscountShare() == null ? BigDecimal.ZERO : item.getBillDiscountShare())))
                .toList();
        return new OrderRow(order.getId(), order.getStoreId(), order.getOrderDate(),
                LifecycleStatuses.order(order.getStatus(), order.isCustomerPickup()),
                payment == null ? null : PaymentStatuses.canonical(payment.getStatus()),
                payment == null ? null : payment.getPaymentMethod(),
                order.getTotalAmount(), order.getTotalDiscount() == null ? BigDecimal.ZERO : order.getTotalDiscount(),
                order.getCouponCode(), order.getCurrencyCode(), fulfilment, lines, paymentInfo);
    }

    private static Coupon coupon(PromotionEntity p) {
        long used = p.getUsageStats() == null || p.getUsageStats().getRedemptionCount() == null
                ? 0 : p.getUsageStats().getRedemptionCount();
        String status = p.getStatus();
        if ("ACTIVE".equals(status)) {
            if (p.getEndAt() != null && LocalDateTime.now().isAfter(p.getEndAt())) status = "EXPIRED";
            else if (p.getMaxGlobalRedemptions() != null && used >= p.getMaxGlobalRedemptions()) status = "USED";
        }
        return new Coupon(p.getId(), p.getStoreId(), p.getName(), p.getCode(), p.getBenefitType(),
                p.getBenefitValue(), p.getMinCartAmount(), p.getMaxDiscountAmount(), p.getEndAt(), status,
                used, p.getMaxGlobalRedemptions());
    }

    private Message post(Long customerId, Long storeId, String sender, String body) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty() || text.length() > 2000)
            throw new IllegalArgumentException("Messages must be 1 to 2000 characters");
        Long user = auth.getCurrentUserId();
        if (user == null) throw new AccessDeniedException("Sign in to send messages");
        LocalDateTime now = LocalDateTime.now();
        Long id = jdbc.queryForObject("INSERT INTO customer_message(customer_id,store_id,sender,sender_user_id,body,created_at) VALUES(?,?,?,?,?,?) RETURNING id",
                Long.class, customerId, storeId, sender, user, text, now);
        return new Message(id, storeId, sender, text, now, false);
    }

    private String newCode(Long businessId) {
        while (true) {
            StringBuilder code = new StringBuilder("VIP");
            for (int i = 0; i < 7; i++) code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            if (promotions.findByBusinessIdAndCodeIgnoreCase(businessId, code.toString()).isEmpty()) return code.toString();
        }
    }

    private static String itemName(OrderItemEntity item) {
        return item.getItemName() == null || item.getItemName().isBlank() ? "Item #" + item.getItemId() : item.getItemName();
    }

    private static boolean negative(BigDecimal value) {
        return value != null && value.signum() < 0;
    }

    private static String join(String separator, String... values) {
        return Stream.of(values).filter(v -> v != null && !v.isBlank()).map(String::strip)
                .collect(Collectors.joining(separator));
    }
}
