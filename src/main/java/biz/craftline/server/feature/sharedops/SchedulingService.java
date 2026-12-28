package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.SecurityContextService;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@Service
public class SchedulingService {
    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;
    private final CustomerNoticeService notices;

    public SchedulingService(NamedParameterJdbcTemplate db, SecurityContextService security,
                             CustomerNoticeService notices) {
        this.db = db;
        this.security = security;
        this.notices = notices;
    }

    public record Hold(long id, long storeId, String date, String time, int durationMinutes, String expiresAt) {}
    public record WaitlistEntry(long id, long storeId, Long customerId, Long serviceId, String date, String time, String status) {}

    public StoreHours.Window window(Long storeId) {
        String hours = db.query("SELECT hours FROM store WHERE id=:id", Map.of("id", storeId),
                rs -> rs.next() ? rs.getString(1) : null);
        return StoreHours.parse(hours);
    }

    public boolean occupiedByHold(Long storeId, LocalDate day, LocalTime start, int duration, Long userId) {
        expireHolds();
        LocalTime finish = start.plusMinutes(duration);
        Integer count = db.queryForObject("""
                SELECT COUNT(*) FROM slot_hold
                WHERE store_id=:store AND hold_date=:day AND expires_at>NOW()
                  AND (:user IS NULL OR user_id<>:user)
                  AND hold_time < :finish AND ADDTIME(hold_time, SEC_TO_TIME(duration_minutes*60)) > :start
                """, new MapSqlParameterSource("store", storeId).addValue("day", day)
                .addValue("user", userId).addValue("start", start.toString())
                .addValue("finish", finish.toString()), Integer.class);
        return count != null && count > 0;
    }

    @Transactional
    public Hold hold(Long storeId, String date, String time, Integer durationMinutes) {
        var day = LocalDate.parse(date.substring(0, 10));
        var start = LocalTime.parse(time.substring(0, 5));
        int duration = durationMinutes == null || durationMinutes < 1 ? 30 : durationMinutes;
        if (!window(storeId).contains(start, duration)) {
            throw new IllegalArgumentException("Choose a time inside store hours");
        }
        Long userId = security.getCurrentUserId();
        if (occupiedByHold(storeId, day, start, duration, userId)) {
            throw new IllegalArgumentException("That slot is already held");
        }
        var expires = LocalDateTime.now().plusMinutes(15);
        db.update("""
                INSERT INTO slot_hold (store_id,user_id,hold_date,hold_time,duration_minutes,expires_at)
                VALUES (:store,:user,:day,:time,:duration,:expires)
                """, new MapSqlParameterSource("store", storeId).addValue("user", userId)
                .addValue("day", day).addValue("time", start.toString().substring(0, 5))
                .addValue("duration", duration).addValue("expires", expires));
        Long id = db.queryForObject("SELECT LAST_INSERT_ID()", Map.of(), Long.class);
        return new Hold(id, storeId, day.toString(), start.toString().substring(0, 5), duration, expires.toString());
    }

    public List<Hold> holds(Long storeId) {
        security.validateStoreAccess(storeId);
        expireHolds();
        return db.query("""
                SELECT id,store_id,hold_date,hold_time,duration_minutes,expires_at
                FROM slot_hold WHERE store_id=:store AND expires_at>NOW() ORDER BY hold_date, hold_time
                """, Map.of("store", storeId), (r, i) -> new Hold(r.getLong("id"), r.getLong("store_id"),
                r.getDate("hold_date").toLocalDate().toString(), r.getString("hold_time"),
                r.getInt("duration_minutes"), r.getTimestamp("expires_at").toLocalDateTime().toString()));
    }

    @Transactional
    public WaitlistEntry joinWaitlist(Long storeId, Long customerId, Long serviceId, String date, String time) {
        var day = LocalDate.parse(date.substring(0, 10));
        Long userId = security.getCurrentUserId();
        db.update("""
                INSERT INTO booking_waitlist (store_id,customer_id,user_id,service_id,requested_date,requested_time,status)
                VALUES (:store,:customer,:user,:service,:day,:time,'WAITING')
                """, new MapSqlParameterSource("store", storeId).addValue("customer", customerId)
                .addValue("user", userId).addValue("service", serviceId).addValue("day", day)
                .addValue("time", time == null || time.isBlank() ? null : time.substring(0, 5)));
        Long id = db.queryForObject("SELECT LAST_INSERT_ID()", Map.of(), Long.class);
        return new WaitlistEntry(id, storeId, customerId, serviceId, day.toString(),
                time == null || time.isBlank() ? null : time.substring(0, 5), "WAITING");
    }

    public List<WaitlistEntry> waitlist(Long storeId) {
        security.validateStoreAccess(storeId);
        return db.query("""
                SELECT id,store_id,customer_id,service_id,requested_date,requested_time,status
                FROM booking_waitlist WHERE store_id=:store AND status IN ('WAITING','OFFERED')
                ORDER BY requested_date, id
                """, Map.of("store", storeId), this::waitRow);
    }

    public List<WaitlistEntry> ownWaitlist() {
        return db.query("""
                SELECT id,store_id,customer_id,service_id,requested_date,requested_time,status
                FROM booking_waitlist WHERE user_id=:user AND status IN ('WAITING','OFFERED')
                ORDER BY requested_date, id
                """, Map.of("user", security.getCurrentUserId()), this::waitRow);
    }

    @Transactional
    public WaitlistEntry offer(Long storeId, Long id) {
        security.validateStoreAccess(storeId);
        int updated = db.update("UPDATE booking_waitlist SET status='OFFERED' WHERE id=:id AND store_id=:store AND status='WAITING'",
                Map.of("id", id, "store", storeId));
        if (updated == 0) throw new IllegalArgumentException("Waitlist entry unavailable");
        var row = db.query("""
                SELECT id,store_id,customer_id,service_id,requested_date,requested_time,status,user_id
                FROM booking_waitlist WHERE id=:id
                """, Map.of("id", id), rs -> {
            if (!rs.next()) return null;
            notices.notifyUser(rs.getLong("user_id"), storeId, "WAITLIST", id,
                    "A slot opened", "Store offered your waitlisted time for " + rs.getDate("requested_date"));
            return waitRow(rs, 0);
        });
        return row;
    }

    public void releaseOwnHold(Long storeId) {
        db.update("DELETE FROM slot_hold WHERE store_id=:store AND user_id=:user",
                Map.of("store", storeId, "user", security.getCurrentUserId()));
    }

    @Scheduled(fixedDelay = 60000)
    void expireHolds() {
        db.getJdbcTemplate().update("DELETE FROM slot_hold WHERE expires_at<=NOW()");
    }

    private WaitlistEntry waitRow(java.sql.ResultSet r, int i) throws java.sql.SQLException {
        return new WaitlistEntry(r.getLong("id"), r.getLong("store_id"),
                r.getObject("customer_id") == null ? null : r.getLong("customer_id"),
                r.getObject("service_id") == null ? null : r.getLong("service_id"),
                r.getDate("requested_date").toLocalDate().toString(), r.getString("requested_time"),
                r.getString("status"));
    }
}
