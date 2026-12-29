package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.analytics.OfferingInsights.*;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
public class OfferingInsightsService {
    enum Kind {
        PRODUCT("store_offered_product", "business_product", "business_product_id", "product_id", "name", 1),
        SERVICE("store_offered_service", "business_service", "business_service_id", "service_id", "service_name", 3);

        final String offering, catalog, link, key, name;
        final int itemType;

        Kind(String offering, String catalog, String link, String key, String name, int itemType) {
            this.offering = offering;
            this.catalog = catalog;
            this.link = link;
            this.key = key;
            this.name = name;
            this.itemType = itemType;
        }
    }

    record Line(long orderId, long offeringId, LocalDate day, String status, boolean pickup, int quantity,
                BigDecimal revenue, String currency) {}
    record Visit(long bookingId, long offeringId, LocalDate day, String status) {}

    private static final Set<String> DROPPED = Set.of("CANCELLED", "REJECTED", "EXPIRED", "FAILED", "RETURNED");

    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;

    public OfferingInsightsService(NamedParameterJdbcTemplate db, SecurityContextService security) {
        this.db = db;
        this.security = security;
    }

    @Transactional(readOnly = true)
    public OfferingInsights insights(Kind kind, List<Long> storeIds, String fromText, String toText, String todayText) {
        LocalDate today = date(todayText, LocalDate.now());
        LocalDate to = date(toText, today);
        LocalDate from = date(fromText, null);
        if (from != null && from.isAfter(to)) throw new IllegalArgumentException("The start date must be on or before the end date");
        boolean sales = security.hasPermission("order.read");
        boolean bookings = kind == Kind.SERVICE && security.hasPermission("booking.read");

        List<Long> stores = scope(storeIds);
        String where = "";
        var params = new MapSqlParameterSource();
        if (stores != null) {
            if (stores.isEmpty()) return new OfferingInsights(text(from), text(to), text(today), sales, bookings,
                    List.of(), List.of(), List.of(), List.of());
            where = " WHERE o.store_id IN (:stores)";
            params.addValue("stores", stores);
        }

        Map<Long, Long> offerings = new LinkedHashMap<>();
        db.query("SELECT o.id, o." + kind.link + " FROM " + kind.offering + " o" + where, params,
                r -> { offerings.put(r.getLong(1), r.getObject(2, Long.class)); });
        if (offerings.isEmpty()) return new OfferingInsights(text(from), text(to), text(today), sales, bookings,
                List.of(), List.of(), List.of(), List.of());

        List<Long> catalogIds = offerings.values().stream().filter(Objects::nonNull).distinct().toList();
        List<Catalog> catalog = catalogIds.isEmpty() ? List.of() : catalog(kind, catalogIds);

        Map<Long, Acc> activity = new HashMap<>();
        List<Event> todayOrders = new ArrayList<>();
        List<Event> todayBookings = new ArrayList<>();
        params.addValue("type", kind.itemType).addValue("kind", kind.name())
                .addValue("start", from == null ? null : from.atStartOfDay())
                .addValue("end", to.plusDays(1).atStartOfDay())
                .addValue("todayStart", today.atStartOfDay())
                .addValue("todayEnd", today.plusDays(1).atStartOfDay());
        String storeFilter = stores == null ? "" : " AND x.store_id IN (:stores)";

        if (sales) {
            String window = from == null ? "(x.order_date < :end OR (x.order_date >= :todayStart AND x.order_date < :todayEnd))"
                    : "((x.order_date >= :start AND x.order_date < :end) OR (x.order_date >= :todayStart AND x.order_date < :todayEnd))";
            List<Line> lines = db.query("""
                    SELECT x.id, i.item_id, x.order_date, x.status, x.customer_pickup, x.currency_code,
                           i.quantity, i.price, i.discount_amount
                    FROM order_items i JOIN orders x ON x.id = i.order_id
                    JOIN %s o ON o.id = i.item_id AND o.store_id = x.store_id
                    WHERE i.item_type = :type AND (i.status IS NULL OR i.status NOT IN ('CANCELLED','RETURNED')) AND
                    """.formatted(kind.offering) + window + storeFilter, params, (r, n) -> {
                String currency = r.getString("currency_code");
                BigDecimal revenue = BigDecimal.valueOf(r.getDouble("price")).multiply(BigDecimal.valueOf(r.getInt("quantity")))
                        .subtract(BigDecimal.valueOf(r.getDouble("discount_amount")));
                return new Line(r.getLong("id"), r.getLong("item_id"), day(r.getTimestamp("order_date")), r.getString("status"),
                        r.getBoolean("customer_pickup"), r.getInt("quantity"), revenue,
                        currency == null || currency.isBlank() ? "INR" : currency.toUpperCase(Locale.ROOT));
            });
            addSales(lines, from, to, today, activity, todayOrders);
        }

        if (bookings) {
            String window = from == null ? "" : " AND (x.appointment_date >= :start OR x.appointment_date >= :todayStart)";
            List<Visit> visits = db.query("""
                    SELECT x.id, s.service_id, x.appointment_date, x.booking_status
                    FROM booking_details x
                    JOIN (SELECT booking_id, store_service_id service_id FROM booking_service
                          UNION SELECT id, service_id FROM booking_details WHERE service_id IS NOT NULL) s ON s.booking_id = x.id
                    JOIN store_offered_service o ON o.id = s.service_id AND o.store_id = x.store_id
                    WHERE x.appointment_date IS NOT NULL
                    """ + window + storeFilter, params, (r, n) -> new Visit(r.getLong(1), r.getLong(2),
                    day(r.getTimestamp(3)), r.getString(4)));
            addBookings(visits, from, to, today, activity, todayBookings);
        }

        db.query("SELECT x.target_id, SUM(x.stars), COUNT(*) FROM customer_rating x WHERE x.kind = :kind" + storeFilter
                + " GROUP BY x.target_id", params, r -> {
            long id = r.getLong(1);
            if (offerings.containsKey(id)) activity.computeIfAbsent(id, k -> new Acc()).rate(r.getLong(2), r.getLong(3));
        });
        if (kind == Kind.PRODUCT) {
            db.query("SELECT r.store_product_id, SUM(r.rating), COUNT(*) FROM store_product_review r JOIN store_offered_product x"
                    + " ON x.id = r.store_product_id WHERE 1=1" + storeFilter + " GROUP BY r.store_product_id", params, r -> {
                activity.computeIfAbsent(r.getLong(1), k -> new Acc()).rate(r.getLong(2), r.getLong(3));
            });
        }

        List<Activity> rows = activity.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> e.getValue().build(e.getKey())).toList();
        return new OfferingInsights(text(from), text(to), text(today), sales, bookings, catalog, rows, todayOrders, todayBookings);
    }

    private List<Long> scope(List<Long> requested) {
        if (requested == null || requested.isEmpty()) return security.getAccessibleStoreIds();
        List<Long> ids = requested.stream().filter(Objects::nonNull).distinct().toList();
        security.validateStoreAccessForAll(ids);
        return ids;
    }

    private List<Catalog> catalog(Kind kind, List<Long> ids) {
        var params = new MapSqlParameterSource("ids", ids);
        Map<Long, List<Ref>> categories = refs(kind, "categories", "category_id", "categories", "name", params);
        Map<Long, List<Ref>> brands = refs(kind, "brands", "brand_id", "brands", "name", params);
        Map<Long, List<Ref>> types = refs(kind, "business_types", "business_type_id", "business_type", "business_name", params);
        fallback(kind, "business_type", "business_type", "business_name", types, params);
        if (kind == Kind.PRODUCT) fallback(kind, "brand", "brands", "name", brands, params);
        String duration = kind == Kind.SERVICE ? "duration" : "NULL";
        return db.query("SELECT id, " + kind.name + ", " + duration + ", search_names FROM " + kind.catalog + " WHERE id IN (:ids)", params,
                (r, n) -> {
                    long id = r.getLong(1);
                    return new Catalog(id, r.getString(2), categories.getOrDefault(id, List.of()),
                            brands.getOrDefault(id, List.of()), types.getOrDefault(id, List.of()), r.getObject(3, Long.class),
                            searchNames(r.getString(4)));
                });
    }

    private List<String> searchNames(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readValue(json,
                    new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {});
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private Map<Long, List<Ref>> refs(Kind kind, String suffix, String column, String table, String label,
                                      MapSqlParameterSource params) {
        Map<Long, List<Ref>> result = new HashMap<>();
        db.query("SELECT j." + kind.key + ", t.id, t." + label + " FROM " + kind.catalog + "_" + suffix + " j JOIN " + table
                + " t ON t.id = j." + column + " WHERE j." + kind.key + " IN (:ids) ORDER BY t." + label, params, r -> {
            result.computeIfAbsent(r.getLong(1), k -> new ArrayList<>()).add(new Ref(r.getLong(2), r.getString(3)));
        });
        return result;
    }

    private void fallback(Kind kind, String column, String table, String label, Map<Long, List<Ref>> into,
                          MapSqlParameterSource params) {
        db.query("SELECT c.id, t.id, t." + label + " FROM " + kind.catalog + " c JOIN " + table + " t ON t.id = c." + column
                + " WHERE c.id IN (:ids)", params, r -> {
            into.putIfAbsent(r.getLong(1), List.of(new Ref(r.getLong(2), r.getString(3))));
        });
    }

    static void addSales(List<Line> lines, LocalDate from, LocalDate to, LocalDate today, Map<Long, Acc> activity,
                         List<Event> todayOrders) {
        Set<Event> seen = new LinkedHashSet<>();
        for (Line line : lines) {
            if (line.day() == null) continue;
            String status = LifecycleStatuses.order(line.status(), line.pickup());
            if (line.day().equals(today) && !DROPPED.contains(status)) seen.add(new Event(line.orderId(), line.offeringId()));
            if (!within(line.day(), from, to) || !LifecycleStatuses.isSettledSale(line.status(), line.pickup())) continue;
            Acc acc = activity.computeIfAbsent(line.offeringId(), k -> new Acc());
            acc.orders.add(line.orderId());
            acc.quantity += line.quantity();
            acc.revenue.merge(line.currency(), line.revenue(), BigDecimal::add);
        }
        todayOrders.addAll(seen);
    }

    static void addBookings(List<Visit> visits, LocalDate from, LocalDate to, LocalDate today, Map<Long, Acc> activity,
                            List<Event> todayBookings) {
        for (Visit visit : visits) {
            String status = LifecycleStatuses.booking(visit.status());
            if (status == null || status.contains("CANCEL") || "REJECTED".equals(status)) continue;
            Acc acc = activity.computeIfAbsent(visit.offeringId(), k -> new Acc());
            if (visit.day().equals(today)) todayBookings.add(new Event(visit.bookingId(), visit.offeringId()));
            if (visit.day().isAfter(today) && LifecycleStatuses.isOpenBooking(status)) acc.upcoming++;
            if (within(visit.day(), from, to)) {
                acc.bookings++;
                if (LifecycleStatuses.closesBookingWork(status)) acc.completed++;
            }
        }
    }

    static final class Acc {
        final Set<Long> orders = new HashSet<>();
        final Map<String, BigDecimal> revenue = new TreeMap<>();
        long quantity, bookings, completed, upcoming, stars, ratings;

        void rate(long sum, long count) {
            stars += sum;
            ratings += count;
        }

        Activity build(long id) {
            Map<String, BigDecimal> money = new TreeMap<>();
            revenue.forEach((code, value) -> money.put(code, AnalyticsCalculator.money(value)));
            Double rating = ratings == 0 ? null : Math.round(stars * 10.0 / ratings) / 10.0;
            return new Activity(id, orders.size(), quantity, money, bookings, completed, upcoming, rating, ratings);
        }
    }

    private static boolean within(LocalDate day, LocalDate from, LocalDate to) {
        return (from == null || !day.isBefore(from)) && !day.isAfter(to);
    }

    private static LocalDate day(Timestamp value) {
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

    private static String text(LocalDate day) {
        return day == null ? null : day.toString();
    }
}
