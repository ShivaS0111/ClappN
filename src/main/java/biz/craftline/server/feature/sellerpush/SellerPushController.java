package biz.craftline.server.feature.sellerpush;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import java.net.URI;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import nl.martijndwars.webpush.Utils;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me/seller-push")
public class SellerPushController {
    private final JdbcTemplate db;
    private final WebPushSender sender;

    public SellerPushController(JdbcTemplate db, WebPushSender sender) {
        this.db = db;
        this.sender = sender;
    }

    public record Subscription(String endpoint, String p256dh, String auth, Long businessId, Long storeId) {}
    public record Device(String id, Long businessId, Long storeId) {}

    @GetMapping
    public Map<String, String> config() {
        UserScopeContextHolder.require();
        return Map.of("publicKey", sender.publicKey());
    }

    static boolean allowedEndpoint(String endpoint) {
        if (endpoint == null || endpoint.length() > 2048 || !endpoint.startsWith("https://")) return false;
        try {
            URI uri = URI.create(endpoint);
            if (uri.getUserInfo() != null || uri.getPort() != -1 || uri.getFragment() != null ||
                    uri.getHost() == null || !uri.getHost().equals(uri.getRawAuthority())) return false;
            return switch (uri.getHost()) {
                case "fcm.googleapis.com" -> uri.getPath().startsWith("/fcm/send/");
                case "updates.push.services.mozilla.com" -> uri.getPath().startsWith("/wpush/");
                case "web.push.apple.com" -> uri.getPath().length() > 1;
                default -> false;
            };
        } catch (IllegalArgumentException ex) { return false; }
    }

    @PostMapping
    @Transactional
    public Device subscribe(@RequestBody Subscription sub) {
        UserScopeContext scope = UserScopeContextHolder.require();
        if (sender.publicKey().isEmpty()) throw new IllegalStateException("Push is not configured");
        if (sub.businessId() == null || !sub.businessId().equals(scope.getActiveBusinessId()) ||
                !java.util.Objects.equals(sub.storeId(), scope.getActiveStoreId()) ||
                !scope.canAccessBusiness(sub.businessId()) || !scope.canAccessStore(sub.storeId()) ||
                !(scope.hasPermission("booking.read") || scope.hasPermission("order.read"))) {
            throw new AccessDeniedException("Select an authorized seller workspace");
        }
        if (!allowedEndpoint(sub.endpoint())) throw new IllegalArgumentException("Invalid push endpoint");
        try {
            if (sub.auth().length() > 32 || sub.p256dh().length() > 96 ||
                    Base64.getUrlDecoder().decode(sub.auth()).length != 16 ||
                    Base64.getUrlDecoder().decode(sub.p256dh()).length != 65) throw new IllegalArgumentException();
            Utils.loadPublicKey(sub.p256dh());
        } catch (Exception invalid) {
            throw new IllegalArgumentException("Invalid push subscription");
        }
        String id = UUID.randomUUID().toString();
        db.update("DELETE FROM seller_push_device WHERE user_id=? AND endpoint_hash=digest(?, 'sha256')",
                scope.getUserId(), sub.endpoint());
        db.update("""
                INSERT INTO seller_push_device
                  (id,user_id,business_id,store_id,session_version,endpoint_hash,endpoint,public_key,auth_secret,expires_at)
                SELECT ?,u.id,?,?,u.session_version,digest(?, 'sha256'),?,?,?,NOW() + INTERVAL '30 days'
                FROM "user" u WHERE u.id=?
                """, id, sub.businessId(), sub.storeId(), sub.endpoint(), sub.endpoint(), sub.p256dh(),
                sub.auth(), scope.getUserId());
        return new Device(id, sub.businessId(), sub.storeId());
    }

    @GetMapping("/{id}")
    public Device status(@PathVariable String id) {
        return db.query("""
                SELECT d.id,d.business_id,d.store_id FROM seller_push_device d JOIN "user" u ON u.id=d.user_id
                WHERE d.user_id=? AND d.id=? AND d.expires_at>NOW() AND d.session_version=u.session_version
                """, (rs, n) -> new Device(rs.getString(1), rs.getLong(2), rs.getObject(3, Long.class)),
                UserScopeContextHolder.require().getUserId(), id).stream().findFirst().orElse(new Device(null,null,null));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String id) {
        db.update("DELETE FROM seller_push_device WHERE id=? AND user_id=?", id, UserScopeContextHolder.require().getUserId());
    }
}
