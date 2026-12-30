package biz.craftline.server.feature.sharedops;

import biz.craftline.server.config.security.SecurityContextService;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class CustomerNoticeService {
    private final NamedParameterJdbcTemplate db;
    private final SecurityContextService security;

    public CustomerNoticeService(NamedParameterJdbcTemplate db, SecurityContextService security) {
        this.db = db;
        this.security = security;
    }

    public record Notice(long id, Long storeId, String kind, Long resourceId, String title, String detail,
                         Instant createdAt, boolean read) {}

    public void notifyBooking(Long bookingId, String status) {
        var row = db.query("""
                SELECT b.id, b.store_id, b.customer_id, c.user_id, b.appointment_date, b.appointment_time
                FROM booking_details b
                JOIN customers c ON c.id=b.customer_id
                WHERE b.id=:id AND c.user_id IS NOT NULL
                """, Map.of("id", bookingId), rs -> rs.next() ? Map.of(
                "store", rs.getLong("store_id"),
                "user", rs.getObject("user_id"),
                "date", String.valueOf(rs.getDate("appointment_date")),
                "time", String.valueOf(rs.getString("appointment_time"))) : null);
        if (row == null || row.get("user") == null) return;
        String title = switch (status == null ? "" : status) {
            case "BOOKING_PLACED" -> "Booking received";
            case "BOOKING_CONFIRMED" -> "Booking confirmed";
            case "CANCELLED" -> "Booking cancelled";
            case "RESCHEDULED" -> "Booking rescheduled";
            default -> null;
        };
        if (title == null) return;
        notifyUser(((Number) row.get("user")).longValue(), ((Number) row.get("store")).longValue(),
                "BOOKING", bookingId, title, "Appointment " + row.get("date") + " " + row.get("time"));
    }

    public void notifyUser(Long userId, Long storeId, String kind, Long resourceId, String title, String detail) {
        if (userId == null) return;
        db.update("""
                INSERT INTO customer_notification (user_id,store_id,kind,resource_id,title,detail,status)
                VALUES (:user,:store,:kind,:resource,:title,:detail,'UNREAD')
                """, new MapSqlParameterSource("user", userId).addValue("store", storeId)
                .addValue("kind", kind).addValue("resource", resourceId)
                .addValue("title", title).addValue("detail", detail));
    }

    public List<Notice> list() {
        return db.query("""
                SELECT id,store_id,kind,resource_id,title,detail,created_at,status
                FROM customer_notification
                WHERE user_id=:user AND status<>'CLEARED'
                ORDER BY id DESC LIMIT 40
                """, Map.of("user", security.getCurrentUserId()), (r, i) -> new Notice(
                r.getLong("id"), r.getObject("store_id") == null ? null : r.getLong("store_id"),
                r.getString("kind"), r.getObject("resource_id") == null ? null : r.getLong("resource_id"),
                r.getString("title"), r.getString("detail"), r.getTimestamp("created_at").toInstant(),
                "READ".equals(r.getString("status"))));
    }

    @Transactional
    public List<Notice> mark(List<Long> ids, String status) {
        if (ids == null || ids.isEmpty() || ids.size() > 40) {
            throw new IllegalArgumentException("Choose up to 40 notifications");
        }
        if (!List.of("READ", "CLEARED").contains(status)) {
            throw new IllegalArgumentException("Unknown notification status");
        }
        db.update("""
                UPDATE customer_notification SET status=:status
                WHERE user_id=:user AND id IN (:ids) AND status<>'CLEARED'
                """, new MapSqlParameterSource("status", status)
                .addValue("user", security.getCurrentUserId()).addValue("ids", ids));
        return list();
    }

    @Scheduled(initialDelay = 120000, fixedDelay = 3600000)
    void remindTomorrow() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        db.query("""
                SELECT b.id, b.store_id, c.user_id, b.appointment_time
                FROM booking_details b
                JOIN customers c ON c.id=b.customer_id
                WHERE CAST(b.appointment_date AS date)=:day AND b.booking_status IN ('BOOKING_CONFIRMED','BOOKING_ACCEPTED')
                  AND c.user_id IS NOT NULL
                """, Map.of("day", tomorrow), rs -> {
            while (rs.next()) {
                long bookingId = rs.getLong("id");
                long userId = rs.getLong("user_id");
                Integer existing = db.queryForObject("""
                        SELECT COUNT(*) FROM customer_notification
                        WHERE user_id=:user AND kind='REMINDER' AND resource_id=:booking
                        """, Map.of("user", userId, "booking", bookingId), Integer.class);
                if (existing == null || existing == 0) {
                    notifyUser(userId, rs.getLong("store_id"), "REMINDER", bookingId,
                            "Appointment reminder", "Tomorrow at " + rs.getString("appointment_time"));
                }
            }
            return null;
        });
    }
}
