package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.capability.CapabilityEngine;
import static biz.craftline.server.feature.capability.Capability.ADD_ON_EXTENDS_DURATION;
import static biz.craftline.server.feature.capability.Capability.PROFESSIONAL_PRICING;
import static biz.craftline.server.feature.capability.Capability.SERVICE_ADD_ONS;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class StaffAvailabilityService {
    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;
    private final CapabilityEngine capabilities;

    public StaffAvailabilityService(NamedParameterJdbcTemplate db, SecurityContextService security, CapabilityEngine capabilities) {
        this.capabilities = capabilities;
        this.db = db;
        this.security = security;
    }

    public record StaffMember(long id, String name) {}
    public record Shift(long id, long membershipId, int weekday, String start, String end) {}
    public record Leave(long id, long membershipId, String date, String reason) {}
    public record StoreService(long id, String name) {}
    public record Eligibility(long membershipId, long storeServiceId) {}
    public record Rota(List<StaffMember> employees, List<Shift> shifts, List<Leave> leave,
                       List<StoreService> services, List<Eligibility> eligibility) {}

    public Rota rota(Long storeId) {
        staffStore(storeId);
        return new Rota(employees(storeId), shifts(storeId), leave(storeId), services(storeId), eligibility(storeId));
    }

    @Transactional
    public Shift saveShift(Long storeId, Long membershipId, Integer weekday, String start, String end) {
        staffStore(storeId);
        requireEmployee(storeId, membershipId);
        if (weekday == null || weekday < 1 || weekday > 7) throw new IllegalArgumentException("Choose a weekday from Monday to Sunday");
        LocalTime from = parseTime(start);
        LocalTime to = parseTime(end);
        if (!to.isAfter(from)) throw new IllegalArgumentException("Shift end must be after the start");
        db.update("""
                INSERT INTO employee_shift (store_id,membership_id,weekday,start_time,end_time)
                VALUES (:store,:member,:day,:start,:end)
                """, new MapSqlParameterSource("store", storeId).addValue("member", membershipId)
                .addValue("day", weekday).addValue("start", from.toString()).addValue("end", to.toString()));
        return shifts(storeId).stream()
                .filter(row -> row.membershipId() == membershipId && row.weekday() == weekday
                        && row.start().startsWith(from.toString().substring(0, 5)))
                .findFirst().orElseThrow();
    }

    @Transactional
    public void deleteShift(Long storeId, Long id) {
        staffStore(storeId);
        db.update("DELETE FROM employee_shift WHERE id=:id AND store_id=:store", Map.of("id", id, "store", storeId));
    }

    @Transactional
    public Leave saveLeave(Long storeId, Long membershipId, String date, String reason) {
        staffStore(storeId);
        requireEmployee(storeId, membershipId);
        LocalDate day = LocalDate.parse(date.substring(0, 10));
        db.update("""
                INSERT INTO employee_leave (store_id,membership_id,leave_date,reason)
                VALUES (:store,:member,:day,:reason)
                ON CONFLICT (store_id, membership_id, leave_date) DO UPDATE SET reason=EXCLUDED.reason
                """, new MapSqlParameterSource("store", storeId).addValue("member", membershipId)
                .addValue("day", day).addValue("reason", reason));
        return leave(storeId).stream()
                .filter(row -> row.membershipId() == membershipId && row.date().equals(day.toString()))
                .findFirst().orElseThrow();
    }

    @Transactional
    public void deleteLeave(Long storeId, Long id) {
        staffStore(storeId);
        db.update("DELETE FROM employee_leave WHERE id=:id AND store_id=:store", Map.of("id", id, "store", storeId));
    }

    @Transactional
    public List<Eligibility> saveEligibility(Long storeId, Long membershipId, List<Long> serviceIds) {
        staffStore(storeId);
        requireEmployee(storeId, membershipId);
        db.update("DELETE FROM employee_service WHERE store_id=:store AND membership_id=:member",
                Map.of("store", storeId, "member", membershipId));
        if (serviceIds != null) {
            for (Long serviceId : serviceIds) {
                requireService(storeId, serviceId);
                db.update("""
                        INSERT INTO employee_service (store_id,membership_id,store_service_id)
                        VALUES (:store,:member,:service)
                        """, Map.of("store", storeId, "member", membershipId, "service", serviceId));
            }
        }
        return eligibility(storeId);
    }

    public record ServicePrice(long membershipId, long storeServiceId, BigDecimal price) {}

    public List<ServicePrice> prices(Long storeId) {
        if (!capabilities.store(storeId).enabled(PROFESSIONAL_PRICING)) return List.of();
        return db.query("""
                SELECT membership_id, store_service_id, price FROM employee_service_price
                WHERE store_id=:store ORDER BY membership_id, store_service_id
                """, Map.of("store", storeId), this::priceRow);
    }

    /** Professional prices for one service, keyed by employee. */
    public Map<Long, BigDecimal> pricesForService(Long storeId, Long serviceId) {
        Map<Long, BigDecimal> prices = new HashMap<>();
        if (storeId == null || serviceId == null || !capabilities.store(storeId).enabled(PROFESSIONAL_PRICING)) return prices;
        db.query("""
                SELECT membership_id, store_service_id, price FROM employee_service_price
                WHERE store_id=:store AND store_service_id=:service
                """, Map.of("store", storeId, "service", serviceId), this::priceRow)
                .forEach(row -> prices.put(row.membershipId(), row.price()));
        return prices;
    }

    /** Professional prices for one employee, keyed by store service. */
    public Map<Long, BigDecimal> pricesForStaff(Long storeId, Long staffId) {
        Map<Long, BigDecimal> prices = new HashMap<>();
        if (storeId == null || staffId == null || !capabilities.store(storeId).enabled(PROFESSIONAL_PRICING)) return prices;
        db.query("""
                SELECT membership_id, store_service_id, price FROM employee_service_price
                WHERE store_id=:store AND membership_id=:member
                """, Map.of("store", storeId, "member", staffId), this::priceRow)
                .forEach(row -> prices.put(row.storeServiceId(), row.price()));
        return prices;
    }

    @Transactional
    public List<ServicePrice> savePrice(Long storeId, Long membershipId, Long serviceId, BigDecimal price) {
        staffStore(storeId);
        capabilities.require(storeId, PROFESSIONAL_PRICING);
        requireEmployee(storeId, membershipId);
        if (serviceId == null) throw new IllegalArgumentException("Choose a service");
        requireService(storeId, serviceId);
        var params = new MapSqlParameterSource("store", storeId).addValue("member", membershipId).addValue("service", serviceId);
        if (price == null) {
            db.update("""
                    DELETE FROM employee_service_price
                    WHERE store_id=:store AND membership_id=:member AND store_service_id=:service
                    """, params);
        } else {
            BigDecimal amount = validPrice(price);
            db.update("""
                    INSERT INTO employee_service_price (store_id,membership_id,store_service_id,price)
                    VALUES (:store,:member,:service,:price)
                    ON CONFLICT (store_id, membership_id, store_service_id) DO UPDATE SET price=EXCLUDED.price
                    """, params.addValue("price", amount));
        }
        return prices(storeId);
    }

    static BigDecimal validPrice(BigDecimal price) {
        if (price.signum() <= 0) throw new IllegalArgumentException("Enter a price above zero");
        if (price.stripTrailingZeros().scale() > 2) throw new IllegalArgumentException("Use at most two decimal places");
        if (price.compareTo(new BigDecimal("9999999999.99")) > 0) throw new IllegalArgumentException("Price is too large");
        return price.setScale(2);
    }

    private ServicePrice priceRow(java.sql.ResultSet r, int i) throws java.sql.SQLException {
        return new ServicePrice(r.getLong("membership_id"), r.getLong("store_service_id"), r.getBigDecimal("price"));
    }

    public boolean canWork(Long storeId, Long staffId, LocalDate day, LocalTime start, int duration, List<Long> serviceIds) {
        try {
            requireWork(storeId, staffId, day, start, duration, serviceIds);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public void requireWork(Long storeId, Long staffId, LocalDate day, LocalTime start, int duration, List<Long> serviceIds) {
        if (staffId == null) return;
        if (onLeave(storeId, staffId, day)) {
            throw new IllegalArgumentException("This employee is on leave");
        }
        if (storeUsesShifts(storeId) && !coversShift(storeId, staffId, day, start, duration)) {
            throw new IllegalArgumentException("This employee is outside shift hours");
        }
        if (serviceIds != null) {
            for (Long serviceId : serviceIds) {
                if (!eligible(storeId, staffId, serviceId)) {
                    throw new IllegalArgumentException("This employee cannot perform this service");
                }
            }
        }
    }

    static boolean covers(LocalTime start, int duration, LocalTime shiftStart, LocalTime shiftEnd) {
        LocalTime finish = start.plusMinutes(duration);
        return !start.isBefore(shiftStart) && !finish.isAfter(shiftEnd);
    }

    private boolean onLeave(Long storeId, Long staffId, LocalDate day) {
        Integer count = db.queryForObject("""
                SELECT COUNT(*) FROM employee_leave
                WHERE store_id=:store AND membership_id=:member AND leave_date=:day
                """, Map.of("store", storeId, "member", staffId, "day", day), Integer.class);
        return count != null && count > 0;
    }

    private boolean storeUsesShifts(Long storeId) {
        Integer count = db.queryForObject("SELECT COUNT(*) FROM employee_shift WHERE store_id=:store",
                Map.of("store", storeId), Integer.class);
        return count != null && count > 0;
    }

    private boolean coversShift(Long storeId, Long staffId, LocalDate day, LocalTime start, int duration) {
        int weekday = day.getDayOfWeek().getValue();
        List<Shift> rows = db.query("""
                SELECT id,membership_id,weekday,start_time,end_time FROM employee_shift
                WHERE store_id=:store AND membership_id=:member AND weekday=:day
                """, Map.of("store", storeId, "member", staffId, "day", weekday), this::shiftRow);
        return rows.stream().anyMatch(row -> covers(start, duration, LocalTime.parse(row.start()), LocalTime.parse(row.end())));
    }

    private boolean eligible(Long storeId, Long staffId, Long serviceId) {
        if (serviceId == null) return true;
        Integer mapped = db.queryForObject("""
                SELECT COUNT(*) FROM employee_service WHERE store_id=:store AND store_service_id=:service
                """, Map.of("store", storeId, "service", serviceId), Integer.class);
        if (mapped == null || mapped == 0) return true;
        Integer own = db.queryForObject("""
                SELECT COUNT(*) FROM employee_service
                WHERE store_id=:store AND membership_id=:member AND store_service_id=:service
                """, Map.of("store", storeId, "member", staffId, "service", serviceId), Integer.class);
        return own != null && own > 0;
    }

    private List<StaffMember> employees(Long storeId) {
        return db.query("""
                SELECT m.id, COALESCE(NULLIF(p.name,''), CONCAT('Employee ', m.id)) AS name
                FROM membership m
                JOIN membership_store_scope s ON s.membership_id=m.id
                JOIN store branch ON branch.id=s.store_id AND branch.business_id=m.business_id
                JOIN "user" u ON u.id=m.user_id AND u.enabled AND u.account_non_locked
                    AND u.account_non_expired AND u.credentials_non_expired
                LEFT JOIN employee_profile p ON p.membership_id=m.id
                WHERE s.store_id=:store AND m.status='ACTIVE'
                ORDER BY name, m.id
                """, Map.of("store", storeId), (r, i) -> new StaffMember(r.getLong("id"), r.getString("name")));
    }

    private List<Shift> shifts(Long storeId) {
        return db.query("""
                SELECT id,membership_id,weekday,start_time,end_time FROM employee_shift
                WHERE store_id=:store ORDER BY membership_id, weekday, start_time
                """, Map.of("store", storeId), this::shiftRow);
    }

    private List<Leave> leave(Long storeId) {
        return db.query("""
                SELECT id,membership_id,leave_date,reason FROM employee_leave
                WHERE store_id=:store ORDER BY leave_date, membership_id
                """, Map.of("store", storeId), (r, i) -> new Leave(r.getLong("id"), r.getLong("membership_id"),
                r.getDate("leave_date").toLocalDate().toString(), r.getString("reason")));
    }

    private List<StoreService> services(Long storeId) {
        return db.query("""
                SELECT id, COALESCE(NULLIF(alias_name,''), CONCAT('Service ', id)) AS name
                FROM store_offered_service WHERE store_id=:store ORDER BY id
                """, Map.of("store", storeId), (r, i) -> new StoreService(r.getLong("id"), r.getString("name")));
    }

    private List<Eligibility> eligibility(Long storeId) {
        return db.query("""
                SELECT membership_id, store_service_id FROM employee_service WHERE store_id=:store
                """, Map.of("store", storeId),
                (r, i) -> new Eligibility(r.getLong("membership_id"), r.getLong("store_service_id")));
    }

    private Shift shiftRow(java.sql.ResultSet r, int i) throws java.sql.SQLException {
        return new Shift(r.getLong("id"), r.getLong("membership_id"), r.getInt("weekday"),
                r.getTime("start_time").toLocalTime().toString(), r.getTime("end_time").toLocalTime().toString());
    }

    private void requireEmployee(Long storeId, Long membershipId) {
        if (membershipId == null) throw new IllegalArgumentException("Choose an employee");
        Integer count = db.queryForObject("""
                SELECT COUNT(*) FROM membership m
                JOIN membership_store_scope s ON s.membership_id=m.id
                JOIN store branch ON branch.id=s.store_id AND branch.business_id=m.business_id
                JOIN "user" u ON u.id=m.user_id AND u.enabled AND u.account_non_locked
                    AND u.account_non_expired AND u.credentials_non_expired
                WHERE m.id=:member AND s.store_id=:store AND m.status='ACTIVE'
                """, Map.of("member", membershipId, "store", storeId), Integer.class);
        if (count == null || count == 0) throw new IllegalArgumentException("Choose an active employee assigned to this store");
    }

    public record AddOn(long parentId, long extraId, String name, BigDecimal price, int minutes, int parentMinutes) {}

    public List<AddOn> addOns(Long storeId, Long parentId) {
        if (!capabilities.store(storeId).enabled(SERVICE_ADD_ONS)) return List.of();
        return db.query("""
                SELECT a.parent_id, a.extra_id, COALESCE(NULLIF(e.alias_name,''), CONCAT('Service ', e.id)), a.price,
                       CASE WHEN extra.duration IS NULL OR extra.duration < 1 THEN 30 ELSE LEAST(extra.duration, 540) END,
                       CASE WHEN parent.duration IS NULL OR parent.duration < 1 THEN 30 ELSE LEAST(parent.duration, 540) END
                FROM service_add_on a
                JOIN store_offered_service p ON p.id=a.parent_id AND p.store_id=a.store_id AND p.status=1
                JOIN store_offered_service e ON e.id=a.extra_id AND e.store_id=a.store_id AND e.status=1
                LEFT JOIN business_service parent ON parent.id=p.business_service_id
                LEFT JOIN business_service extra ON extra.id=e.business_service_id
                WHERE a.store_id=:store AND (:parent IS NULL OR a.parent_id=:parent)
                ORDER BY a.parent_id, e.alias_name
                """, new MapSqlParameterSource("store", storeId).addValue("parent", parentId),
                (r,i) -> new AddOn(r.getLong(1), r.getLong(2), r.getString(3), r.getBigDecimal(4), r.getInt(5), r.getInt(6)));
    }

    public boolean extendsAddOnDuration(Long storeId) {
        return capabilities.store(storeId).enabled(ADD_ON_EXTENDS_DURATION);
    }

    public int serviceMinutes(Long storeId, Long serviceId) {
        var minutes = db.query("""
                SELECT b.duration FROM store_offered_service s
                JOIN business_service b ON b.id=s.business_service_id AND b.business_id=s.business_id
                WHERE s.store_id=:store AND s.id=:service
                """, Map.of("store", storeId, "service", serviceId),
                (r,i) -> r.getObject(1) == null ? null : r.getLong(1));
        if (minutes.isEmpty() || minutes.get(0) == null || minutes.get(0) < 1) return 30;
        return (int) Math.min(minutes.get(0), 541L);
    }

    public int paidMinutes(Long storeId, long parentId, List<Long> addOnIds, int parentMinutes) {
        if (addOnIds == null || addOnIds.isEmpty() || !extendsAddOnDuration(storeId)) return parentMinutes;
        addOnPrices(storeId, List.of(parentId), addOnIds);
        int extra = 0;
        for (var row : addOns(storeId, parentId)) {
            if (addOnIds.contains(row.extraId())) extra += Math.max(row.minutes(), 1);
        }
        return parentMinutes + extra;
    }

    public void applyStaffDuration(biz.craftline.server.feature.ordermanagement.domain.model.BookingDetails booking,
                                   List<Long> storedServiceIds, Long storedServiceId, Integer storedDuration) {
        if (booking.getSubscriptionId() != null || booking.getSubscriptionSeatId() != null) return;
        Long storeId = booking.getStoreId();
        Long parent = booking.getServiceId() != null ? booking.getServiceId() : storedServiceId;
        List<Long> extras = booking.getAddOnIds();
        if ((extras == null || extras.isEmpty()) && storedServiceIds != null && parent != null) {
            extras = storedServiceIds.stream().filter(id -> !parent.equals(id)).toList();
            var paired = addOns(storeId, parent).stream().map(AddOn::extraId).collect(java.util.stream.Collectors.toSet());
            if (extras.isEmpty() || !paired.containsAll(extras)) extras = List.of();
        }
        if (parent == null || extras == null || extras.isEmpty()) return;
        int parentMinutes = serviceMinutes(storeId, parent);
        int window = paidMinutes(storeId, parent, extras, parentMinutes);
        int requested = booking.getDurationMinutes() == null || booking.getDurationMinutes() < 1
                ? (storedDuration == null || storedDuration < 1 ? parentMinutes : storedDuration)
                : booking.getDurationMinutes();
        booking.setDurationMinutes(extendsAddOnDuration(storeId) ? Math.max(requested, window) : requested);
    }

    public List<AddOn> storeAddOns(Long storeId) {
        security.validateStoreAccess(storeId);
        return addOns(storeId, null);
    }

    @Transactional
    public List<AddOn> saveAddOn(Long storeId, long parent, long extra, BigDecimal price, boolean remove) {
        security.validateStoreAccess(storeId);
        capabilities.require(storeId, SERVICE_ADD_ONS);
        if (parent == extra) throw new IllegalArgumentException("Choose two different services");
        requireService(storeId, parent);
        requireService(storeId, extra);
        var args = new MapSqlParameterSource("store", storeId).addValue("parent", parent).addValue("extra", extra);
        if (remove) {
            db.update("DELETE FROM service_add_on WHERE store_id=:store AND parent_id=:parent AND extra_id=:extra", args);
        } else {
            if (price == null || price.signum() <= 0 || price.scale() > 2 || price.precision()-price.scale() > 10)
                throw new IllegalArgumentException("Enter a positive price with at most two decimal places");
            if (db.queryForObject("SELECT COUNT(*) FROM store_offered_service WHERE store_id=:store AND status=1 AND id IN (:parent,:extra)", args, Integer.class) != 2)
                throw new IllegalArgumentException("Choose active services");
            db.update("""
                    INSERT INTO service_add_on(store_id,parent_id,extra_id,price) VALUES (:store,:parent,:extra,:price)
                    ON CONFLICT (store_id, parent_id, extra_id) DO UPDATE SET price=EXCLUDED.price
                    """, args.addValue("price", price));
        }
        return addOns(storeId, null);
    }

    public Map<Long,BigDecimal> addOnPrices(Long store, List<Long> base, List<Long> extras) {
        capabilities.require(store, SERVICE_ADD_ONS);
        if (base == null || base.size() != 1 || base.get(0) == null)
            throw new IllegalArgumentException("Choose one base service for add-ons");
        var prices = new java.util.LinkedHashMap<Long,BigDecimal>();
        for (var row : addOns(store, base.get(0))) {
            if (extras.contains(row.extraId())) prices.put(row.extraId(), row.price());
        }
        if (prices.size() != extras.size()) throw new IllegalArgumentException("Invalid or duplicate service add-on");
        return prices;
    }

    private void requireService(Long storeId, Long serviceId) {
        Integer count = db.queryForObject(
                "SELECT COUNT(*) FROM store_offered_service WHERE id=:id AND store_id=:store",
                Map.of("id", serviceId, "store", storeId), Integer.class);
        if (count == null || count == 0) throw new IllegalArgumentException("Service is not offered by this store");
    }

    private void staffStore(Long storeId) {
        security.validateStoreAccess(storeId);
        security.requireOperationalStore(storeId);
    }

    private LocalTime parseTime(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Choose a shift time");
        return LocalTime.parse(value.substring(0, 5));
    }
}
