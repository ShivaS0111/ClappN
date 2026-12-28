package biz.craftline.server.feature.capability;

import biz.craftline.server.config.security.UserScopeContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.*;
import static biz.craftline.server.feature.capability.Capability.*;

@Service
@RequiredArgsConstructor
public class CapabilityEngine {
    private final JdbcTemplate jdbc;

    public record Policy(Map<Capability,Integer> values) {
        public int value(Capability key) {
            return values.getOrDefault(key, key.platformDefault);
        }

        public boolean enabled(Capability key) {
            return value(key) == 1 && (key != HOME_VISITS || enabled(BOOKINGS));
        }

        public void require(Capability key) {
            if (!enabled(key)) throw new AccessDeniedException(key.label + " disabled for this store");
        }

        public boolean allowsDuration(int minutes) {
            return value(MAX_BOOKING_MINUTES) == 0 || minutes <= value(MAX_BOOKING_MINUTES);
        }
    }

    // Join through the actual store so a supplied workspace cannot replace its parent or type.
    private static final String POLICY_SQL = """
        SELECT s.id, c.setting_key, c.setting_value FROM store s
        LEFT JOIN capability_setting c ON c.store_id=s.id OR c.business_id=s.business_id
                                      OR c.type_id=s.business_type
        WHERE %s
        ORDER BY CASE WHEN c.store_id IS NOT NULL THEN 3
                      WHEN c.business_id IS NOT NULL THEN 2 ELSE 1 END
        """;

    private Map<Long,Policy> policies(String where, Object... args) {
        Map<Long,Policy> result = new LinkedHashMap<>();
        jdbc.query(POLICY_SQL.formatted(where), rs -> {
            Policy policy = result.computeIfAbsent(rs.getLong(1), id -> new Policy(new EnumMap<>(Capability.class)));
            if (rs.getString(2) != null) policy.values.put(Capability.valueOf(rs.getString(2)), rs.getInt(3));
        }, args);
        return result;
    }

    public Policy store(Long id) {
        if (id == null) throw new IllegalArgumentException("Choose a store");
        Policy policy = policies("s.id=?", id).get(id);
        if (policy == null) throw new AccessDeniedException("Store unavailable");
        return policy;
    }

    public void require(Long storeId, Capability capability) {
        store(storeId).require(capability);
    }

    public void checkBooking(Long storeId, String location, Integer duration) {
        var policy = store(storeId);
        policy.require("HOME".equals(location) ? HOME_VISITS : BOOKINGS);
        if (!policy.allowsDuration(duration == null || duration < 1 ? 30 : duration)) {
            throw new IllegalArgumentException("Booking exceeds the store's maximum duration");
        }
    }

    public static boolean canManage(UserScopeContext scope) {
        Long business = scope.getActiveBusinessId();
        return scope.isUnrestricted() || (business != null && scope.canAccessBusinessWideStores(business)
                && scope.hasPermission("business.update")
                && (scope.hasRole("BUSINESS_OWNER") || scope.hasRole("BUSINESS_ADMIN")));
    }

    // In an aggregate workspace retain a destination if any authorized active branch uses it.
    public List<String> disabledPaths(UserScopeContext scope) {
        return disabledCapabilities(scope).stream().flatMap(key -> key.paths.stream()).toList();
    }

    public List<Capability> disabledCapabilities(UserScopeContext scope) {
        Long business = scope.getActiveBusinessId();
        Long store = scope.getActiveStoreId();
        Collection<Policy> visible;
        if (store != null) {
            visible = policies("s.id=?", store).values();
        } else if (business != null) {
            var branches = policies("s.business_id=? AND s.status=1", business).entrySet().stream()
                    .filter(e -> scope.canAccessStore(e.getKey())).map(Map.Entry::getValue).toList();
            visible = branches.isEmpty() ? List.of(new Policy(overrides("business_id", business))) : branches;
        } else {
            return List.of();
        }
        return Arrays.stream(Capability.values()).filter(key -> key.maximum == 1)
                .filter(key -> visible.stream().noneMatch(p -> p.enabled(key))).toList();
    }

    Map<Capability,Integer> overrides(String column, Long id) {
        Map<Capability,Integer> result = new EnumMap<>(Capability.class);
        jdbc.query("SELECT setting_key, setting_value FROM capability_setting WHERE " + column + "=?",
                rs -> { result.put(Capability.valueOf(rs.getString(1)), rs.getInt(2)); }, id);
        return result;
    }
}
