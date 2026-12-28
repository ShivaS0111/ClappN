package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.analytics.AnalyticsCalculator.*;
import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class AnalyticsService {
    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;

    public AnalyticsService(NamedParameterJdbcTemplate db, SecurityContextService security) {
        this.db = db;
        this.security = security;
    }

    @Transactional(readOnly = true)
    public AnalyticsReport report(Long businessId, Long storeId, String fromText, String toText,
                                  String granularity, String currencyCode) {
        LocalDate to = date(toText, LocalDate.now());
        LocalDate from = date(fromText, null);
        if (from != null && from.isAfter(to)) throw new IllegalArgumentException("The start date must be on or before the end date");
        List<Store> stores = stores(businessId, storeId);
        Access access = new Access(security.hasPermission("customer.read"), security.hasPermission("booking.read"),
                security.hasPermission("subscription.read"));
        if (stores.isEmpty()) {
            String currency = currencyCode == null || currencyCode.isBlank() ? "INR" : currencyCode.strip().toUpperCase(Locale.ROOT);
            return new AnalyticsCalculator(new Input(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                    from, to, granularity, currency).build(List.of(currency), access);
        }
        List<Long> ids = stores.stream().map(Store::id).toList();
        LocalDate since = AnalyticsCalculator.previousStart(from, to);
        var params = new MapSqlParameterSource("stores", ids)
                .addValue("end", to.plusDays(1).atStartOfDay())
                .addValue("since", since == null ? null : since.atStartOfDay());
        String window = since == null ? "" : " AND o.order_date >= :since";

        List<Order> orders = db.query("""
                SELECT o.id, o.store_id, o.customer_id, o.order_date, o.total_amount, o.status, o.currency_code,
                       o.customer_pickup, o.customer_delivery, o.delivery_info_id, o.cash_refunded_minor,
                       p.payment_method, p.status payment_status
                FROM orders o LEFT JOIN payment_info p ON p.id = o.payment_info_id
                WHERE o.store_id IN (:stores) AND o.order_date < :end
                """, params, (r, i) -> {
            boolean pickup = r.getBoolean("customer_pickup");
            boolean delivery = r.getBoolean("customer_delivery") || (!pickup && r.getObject("delivery_info_id") != null);
            Long refunded = r.getObject("cash_refunded_minor", Long.class);
            return new Order(r.getLong("id"), r.getLong("store_id"), r.getObject("customer_id", Long.class),
                    day(r, "order_date"), r.getBigDecimal("total_amount"), r.getString("status"),
                    currency(r.getString("currency_code")), pickup, delivery, r.getString("payment_method"),
                    r.getString("payment_status"), refunded == null ? null : BigDecimal.valueOf(refunded, 2));
        });

        TreeSet<String> currencies = new TreeSet<>();
        stores.forEach(s -> currencies.add(s.currency()));
        orders.forEach(o -> currencies.add(o.currency()));
        String currency = currencyCode == null || currencyCode.isBlank() ? defaultCurrency(stores, orders)
                : currencyCode.strip().toUpperCase(Locale.ROOT);
        if (!currencies.contains(currency)) throw new IllegalArgumentException("Choose a currency used by these stores");

        List<Line> lines = db.query("""
                SELECT i.order_id, i.item_type, i.item_id, i.item_name, i.quantity, i.price, i.discount_amount
                FROM order_items i JOIN orders o ON o.id = i.order_id
                WHERE o.store_id IN (:stores) AND o.order_date < :end
                  AND (i.status IS NULL OR i.status NOT IN ('CANCELLED','RETURNED'))
                """ + window, params, (r, i) -> new Line(r.getLong("order_id"), r.getLong("item_type"), r.getLong("item_id"),
                r.getString("item_name"), r.getInt("quantity"), lineRevenue(r)));

        List<Long> businesses = businessWide(stores, storeId);
        String customerScope = "store_id IN (:stores)";
        if (!businesses.isEmpty()) {
            params.addValue("businesses", businesses);
            customerScope += " OR (store_id IS NULL AND business_id IN (:businesses))";
        }
        List<Customer> customers = db.query("""
                SELECT id, store_id, business_id, user_id, first_name, last_name, phone, city, state, zip_code, country,
                       COALESCE(join_date, created_at) joined
                FROM customers WHERE\s""" + customerScope, params, (r, i) -> new Customer(r.getLong("id"),
                r.getObject("store_id", Long.class), r.getObject("business_id", Long.class), r.getObject("user_id", Long.class),
                name(r.getString("first_name"), r.getString("last_name"), "Customer " + r.getLong("id")), r.getString("phone"),
                r.getString("city"), r.getString("state"), r.getString("zip_code"), r.getString("country"), day(r, "joined")));

        List<Offering> offerings = new ArrayList<>(db.query("""
                SELECT p.id, p.store_id, COALESCE(NULLIF(p.alias_name,''), b.name) name, s.available
                FROM store_offered_product p
                LEFT JOIN business_product b ON b.id = p.business_product_id
                LEFT JOIN store_inventory s ON s.store_id = p.store_id AND s.product_id = p.id
                WHERE p.store_id IN (:stores) AND p.status = 1
                """, params, (r, i) -> new Offering("PRODUCT", r.getLong("id"), r.getLong("store_id"),
                name(r.getString("name"), null, "Product " + r.getLong("id")), r.getInt("available"))));
        offerings.addAll(db.query("""
                SELECT s.id, s.store_id, COALESCE(NULLIF(s.alias_name,''), b.service_name) name
                FROM store_offered_service s LEFT JOIN business_service b ON b.id = s.business_service_id
                WHERE s.store_id IN (:stores) AND s.status = 1
                """, params, (r, i) -> new Offering("SERVICE", r.getLong("id"), r.getLong("store_id"),
                name(r.getString("name"), null, "Service " + r.getLong("id")), null)));

        List<Booking> bookings = !access.bookings() ? List.of() : db.query("""
                SELECT b.id, b.store_id, b.appointment_date, b.booking_status, b.location_type, b.staff_id,
                       e.name staff_name, e.first_name, e.last_name,
                       i.price, i.quantity, i.discount_amount, o.status order_status, o.customer_pickup, o.currency_code
                FROM booking_details b
                LEFT JOIN employee_profile e ON e.membership_id = b.staff_id
                LEFT JOIN order_items i ON i.id = b.order_item_id
                LEFT JOIN orders o ON o.id = i.order_id AND o.store_id = b.store_id
                WHERE b.store_id IN (:stores) AND b.appointment_date < :end
                """ + (since == null ? "" : " AND b.appointment_date >= :since"), params, (r, i) -> {
            String orderStatus = r.getString("order_status");
            boolean billed = orderStatus != null && currency.equals(currency(r.getString("currency_code")))
                    && LifecycleStatuses.isSettledSale(orderStatus, r.getBoolean("customer_pickup"));
            String staff = r.getString("staff_name");
            if (staff == null || staff.isBlank()) staff = name(r.getString("first_name"), r.getString("last_name"), null);
            return new Booking(r.getLong("id"), r.getLong("store_id"), day(r, "appointment_date"), r.getString("booking_status"),
                    r.getString("location_type"), r.getObject("staff_id", Long.class), staff, billed ? lineRevenue(r) : BigDecimal.ZERO);
        });

        List<Subscription> subscriptions = !access.subscriptions() ? List.of() : db.query("""
                SELECT store_id, status, start_date, previous_subscription_id FROM customer_subscription
                WHERE store_id IN (:stores)
                """, params, (r, i) -> new Subscription(r.getLong("store_id"), r.getString("status"),
                r.getDate("start_date").toLocalDate(), r.getObject("previous_subscription_id") != null));

        return new AnalyticsCalculator(new Input(stores, orders, lines, customers, offerings, bookings, subscriptions),
                from, to, granularity, currency).build(List.copyOf(currencies), access);
    }

    private List<Store> stores(Long businessId, Long storeId) {
        var params = new MapSqlParameterSource();
        String where;
        if (storeId != null) {
            security.validateStoreAccess(storeId);
            where = "id = :store";
            params.addValue("store", storeId);
            if (businessId != null) {
                security.validateBusinessAccess(businessId);
                where += " AND business_id = :business";
                params.addValue("business", businessId);
            }
        } else {
            List<Long> allowed = security.getAccessibleStoreIds();
            where = "status = 1";
            if (businessId != null) {
                security.validateBusinessAccess(businessId);
                UserScopeContext scope = UserScopeContextHolder.get();
                if (scope != null && !scope.isUnrestricted()) allowed = scope.getWorkspaceStoreIds() == null ? List.of() : scope.getWorkspaceStoreIds();
                where += " AND business_id = :business";
                params.addValue("business", businessId);
            }
            if (allowed != null) {
                if (allowed.isEmpty()) return List.of();
                where += " AND id IN (:allowed)";
                params.addValue("allowed", allowed);
            }
        }
        List<Store> stores = db.query("SELECT id, store_name, business_id, country_code FROM store WHERE " + where + " ORDER BY store_name",
                params, (r, i) -> new Store(r.getLong("id"), name(r.getString("store_name"), null, "Store " + r.getLong("id")), r.getObject("business_id", Long.class),
                        r.getString("country_code") == null ? "IN" : r.getString("country_code"),
                        StoreCurrency.code(r.getString("country_code"))));
        if (storeId != null && stores.isEmpty()) throw new AccessDeniedException("Store unavailable");
        return stores;
    }

    /** Businesses whose business-level customers belong in this report. */
    private List<Long> businessWide(List<Store> stores, Long storeId) {
        if (storeId != null) return List.of();
        UserScopeContext scope = UserScopeContextHolder.get();
        boolean all = scope == null ? security.isSystemAdmin() : scope.isUnrestricted();
        return stores.stream().map(Store::businessId).filter(Objects::nonNull).distinct()
                .filter(id -> all || (scope != null && scope.canAccessBusinessWideStores(id))).toList();
    }

    private static String defaultCurrency(List<Store> stores, List<Order> orders) {
        Map<String, Long> counts = orders.stream().collect(Collectors.groupingBy(Order::currency, Collectors.counting()));
        return counts.entrySet().stream().max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).orElse(stores.get(0).currency());
    }

    private static BigDecimal lineRevenue(ResultSet r) throws SQLException {
        BigDecimal gross = BigDecimal.valueOf(r.getDouble("price")).multiply(BigDecimal.valueOf(r.getInt("quantity")));
        return gross.subtract(BigDecimal.valueOf(r.getDouble("discount_amount")));
    }

    private static String currency(String code) {
        return code == null || code.isBlank() ? "INR" : code.toUpperCase(Locale.ROOT);
    }

    private static LocalDate day(ResultSet r, String column) throws SQLException {
        Timestamp value = r.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime().toLocalDate();
    }

    private static LocalDate date(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Use dates in YYYY-MM-DD format");
        }
    }

    private static String name(String first, String last, String fallback) {
        String value = Stream.of(first, last).filter(v -> v != null && !v.isBlank()).map(String::strip).collect(Collectors.joining(" "));
        return value.isEmpty() ? fallback : value;
    }
}
