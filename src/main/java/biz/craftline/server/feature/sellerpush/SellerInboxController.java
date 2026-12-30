package biz.craftline.server.feature.sellerpush;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/seller-notifications")
public class SellerInboxController {
    private final NamedParameterJdbcTemplate db;

    public SellerInboxController(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    public record Entry(long id, long storeId, String kind, long resourceId, String eventName,
                        String detail, Instant createdAt, boolean read) {}
    public enum Status { READ, UNREAD, CLEARED }
    public record Change(Set<Long> ids, Status status) {}

    static List<String> kinds(UserScopeContext scope) {
        List<String> result = new ArrayList<>();
        if (scope.hasPermission("order.read")) result.add("order");
        if (scope.hasPermission("booking.read")) result.add("booking");
        boolean staff = scope.isUnrestricted() || (scope.getRoles() != null && scope.getRoles().stream()
                .anyMatch(r -> !"CUSTOMER".equalsIgnoreCase(r) && !"GUEST".equalsIgnoreCase(r)));
        if (staff && scope.hasPermission("customer.read") && scope.hasPermission("order.read")) result.add("message");
        return result;
    }

    @GetMapping
    public List<Entry> list() {
        return visible(UserScopeContextHolder.require());
    }

    private List<Entry> visible(UserScopeContext scope) {
        Long business = scope.getActiveBusinessId();
        List<Long> stores = scope.getWorkspaceStoreIds();
        var allowed = kinds(scope);
        if (business == null || !scope.canAccessBusiness(business) || allowed.isEmpty()
                || (!scope.isUnrestricted() && (stores == null || stores.isEmpty()))) return List.of();

        var params = new MapSqlParameterSource("business", business)
                .addValue("user", scope.getUserId()).addValue("kinds", allowed);
        String filter = "";
        if (!scope.isUnrestricted()) {
            filter += " AND n.store_id IN (:stores)";
            params.addValue("stores", stores);
        }
        if (scope.getActiveStoreId() != null) {
            filter += " AND n.store_id=:store";
            params.addValue("store", scope.getActiveStoreId());
        }
        // Limit before hiding cleared rows so clearing never pulls older alerts into view.
        return db.query("""
                SELECT recent.*,st.status FROM (
                  SELECT n.* FROM seller_notification n
                  JOIN store s ON s.id=n.store_id AND s.business_id=n.business_id AND s.status=1
                  JOIN business b ON b.id=n.business_id AND b.status=1
                  WHERE n.business_id=:business AND n.kind IN (:kinds)
                """ + filter + """
                  ORDER BY n.id DESC LIMIT 30
                ) recent
                LEFT JOIN seller_notification_state st ON st.notification_id=recent.id AND st.user_id=:user
                WHERE st.status IS NULL OR st.status<>'CLEARED'
                ORDER BY recent.id DESC
                """, params, (r,i) -> new Entry(r.getLong("id"), r.getLong("store_id"),
                r.getString("kind"), r.getLong("resource_id"), r.getString("event_name"),
                r.getString("detail"), r.getTimestamp("created_at").toInstant(),
                "READ".equals(r.getString("status"))));
    }

    @PostMapping
    @Transactional
    public List<Entry> change(@RequestBody Change change) {
        var scope = UserScopeContextHolder.require();
        if (change.status() == null || change.ids() == null || change.ids().isEmpty() || change.ids().size() > 30)
            throw new IllegalArgumentException("Choose up to 30 notifications");
        var ids = visible(scope).stream().map(Entry::id).toList();
        if (!ids.containsAll(change.ids())) throw new AccessDeniedException("Notification unavailable");
        var rows = change.ids().stream().sorted().map(id -> new MapSqlParameterSource("id", id)
                .addValue("user", scope.getUserId()).addValue("status", change.status().name()))
                .toArray(MapSqlParameterSource[]::new);
        db.batchUpdate("""
                INSERT INTO seller_notification_state (user_id,notification_id,status) VALUES (:user,:id,:status)
                ON CONFLICT (user_id, notification_id) DO UPDATE SET status=CASE WHEN seller_notification_state.status='CLEARED' THEN 'CLEARED' ELSE EXCLUDED.status END
                """, rows);
        return visible(scope);
    }

    @Scheduled(initialDelay = 3600000, fixedDelay = 3600000)
    void expire() {
        db.getJdbcTemplate().update("DELETE FROM seller_notification WHERE id IN (SELECT id FROM seller_notification WHERE created_at < NOW() - INTERVAL '90 days' LIMIT 5000)");
    }
}
