package biz.craftline.server.feature.sellerpush;

import biz.craftline.server.config.security.UserScopeResolver;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
class SellerPushWorker {
    private static final Logger log = LoggerFactory.getLogger(SellerPushWorker.class);
    private final JdbcTemplate db;
    private final UserScopeResolver scopes;
    private final WebPushSender sender;

    SellerPushWorker(JdbcTemplate db, UserScopeResolver scopes, WebPushSender sender) {
        this.db = db;
        this.scopes = scopes;
        this.sender = sender;
    }

    record Delivery(long id, String device, long user, String email, long business, long store, String kind,
                    long resource, String event, String endpoint, String publicKey, String auth, boolean active) {}

    @Scheduled(fixedDelay = 1500, initialDelay = 5000)
    void poll() {
        if (sender.publicKey().isEmpty()) return;
        var batch = db.query("""
                SELECT q.id,q.device_id,d.user_id,u.email,d.business_id,q.store_id,q.kind,q.resource_id,
                    q.event_name,d.endpoint,d.public_key,d.auth_secret,
                    (u.enabled AND u.account_non_locked AND u.account_non_expired AND u.credentials_non_expired
                     AND u.session_version=d.session_version AND d.expires_at>NOW()
                     AND s.status=1 AND b.status=1 AND s.business_id=d.business_id
                     AND (d.store_id IS NULL OR d.store_id=q.store_id)) AS active
                FROM seller_push_delivery q JOIN seller_push_device d ON q.device_id=d.id
                JOIN user u ON u.id=d.user_id LEFT JOIN store s ON s.id=q.store_id
                LEFT JOIN business b ON b.id=d.business_id
                WHERE q.next_attempt<=NOW() AND q.attempts<5 AND q.created_at>DATE_SUB(NOW(),INTERVAL 10 MINUTE)
                ORDER BY q.id LIMIT 25
                """, (r,n) -> new Delivery(r.getLong(1),r.getString(2),r.getLong(3),r.getString(4),
                r.getLong(5),r.getLong(6),r.getString(7),r.getLong(8),r.getString(9),r.getString(10),
                r.getString(11),r.getString(12),r.getBoolean(13)));
        for (var delivery : batch) {
            // A lease prevents concurrent servers from sending the same queued notification.
            if (db.update("""
                    UPDATE seller_push_delivery SET next_attempt=TIMESTAMPADD(SECOND,30*(attempts+1),NOW()),
                    attempts=attempts+1 WHERE id=? AND next_attempt<=NOW() AND attempts<5
                    """, delivery.id()) == 1) deliver(delivery);
        }
    }

    void deliver(Delivery d) {
        try {
            if (d.active()) {
                var scope = scopes.resolve(d.email(), d.store(), d.business());
                if (Long.valueOf(d.user()).equals(scope.getUserId()) && scope.canAccessStore(d.store())
                        && scope.canAccessBusiness(d.business()) && scope.hasPermission(d.kind() + ".read")) {
                    int status = sender.send(d.endpoint(), d.publicKey(), d.auth(), Map.of(
                            "device", d.device(), "kind", d.kind(), "event", d.event(),
                            "id", d.resource(), "store", d.store(), "delivery", d.id()));
                    if (status == 410 || status == 404) {
                        db.update("DELETE FROM seller_push_device WHERE id=?", d.device());
                        return;
                    }
                    if (status < 200 || status >= 300) {
                        log.warn("Seller push delivery {} returned HTTP {}", d.id(), status);
                        if (status >= 500 || status == 429 || status == 408) return;
                    }
                }
            }
        } catch (AccessDeniedException denied) {
            // The seller lost access after the event was queued.
        } catch (Exception failure) {
            log.warn("Seller push delivery {} will retry ({})", d.id(), failure.getClass().getSimpleName());
            return;
        }
        db.update("DELETE FROM seller_push_delivery WHERE id=?", d.id());
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    void cleanup() {
        if (sender.publicKey().isEmpty()) return;
        db.update("DELETE FROM seller_push_delivery WHERE attempts>=5 OR created_at<=DATE_SUB(NOW(),INTERVAL 10 MINUTE)");
        db.update("DELETE FROM seller_push_device WHERE expires_at<=NOW()");
    }
}
