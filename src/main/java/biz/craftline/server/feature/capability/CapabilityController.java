package biz.craftline.server.feature.capability;

import biz.craftline.server.config.security.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/capabilities")
@RequiredArgsConstructor
public class CapabilityController {
    private final CapabilityEngine engine;
    private final JdbcTemplate jdbc;
    private final SecurityContextService security;

    public enum Level {
        TYPE("type_id", "business_type"), BUSINESS("business_id", "business"), STORE("store_id", "store");
        final String column, table;
        Level(String column, String table) { this.column = column; this.table = table; }
    }

    public record Entry(Capability key, String label, int maximum, Integer overrideValue, int inherited) {}
    public record Target(Long id, String name) {}
    public record Change(String mode, Integer value) {}

    private UserScopeContext authorize(Level level, Long id) {
        var scope = UserScopeContextHolder.require();
        Long business = scope.getActiveBusinessId();
        boolean allowed = switch (level) {
            case TYPE -> scope.isUnrestricted();
            case BUSINESS -> id.equals(business);
            case STORE -> business != null && id.equals(scope.getActiveStoreId()) && scope.canAccessStore(id)
                    && !jdbc.queryForList("SELECT id FROM store WHERE id=? AND business_id=?", Long.class, id, business).isEmpty();
        };
        if (!allowed || !CapabilityEngine.canManage(scope)) throw new AccessDeniedException("Configuration access denied");
        return scope;
    }

    @GetMapping("/types")
    public List<Target> types() {
        if (!UserScopeContextHolder.require().isUnrestricted()) throw new AccessDeniedException("Administrator required");
        return jdbc.query("SELECT id,business_name FROM business_type ORDER BY business_name",
                (rs, i) -> new Target(rs.getLong(1), rs.getString(2)));
    }

    @GetMapping("/{level}/{id}")
    public List<Entry> settings(@PathVariable Level level, @PathVariable Long id) {
        var scope = authorize(level, id);
        var overrides = engine.overrides(level.column, id);
        Map<Capability,Integer> inherited = new EnumMap<>(Capability.class);
        if (level == Level.STORE) {
            Long type = jdbc.queryForObject("SELECT business_type FROM store WHERE id=?", Long.class, id);
            if (type != null) inherited.putAll(engine.overrides("type_id", type));
            inherited.putAll(engine.overrides("business_id", scope.getActiveBusinessId()));
        }
        return Arrays.stream(Capability.values()).map(key -> new Entry(key, key.label, key.maximum,
                overrides.get(key), inherited.getOrDefault(key, key.platformDefault))).toList();
    }

    @PutMapping("/{level}/{id}/{key}")
    @Transactional
    public List<Entry> save(@PathVariable Level level, @PathVariable Long id, @PathVariable Capability key,
                            @RequestBody Change change) {
        var scope = authorize(level, id);
        boolean reset = "INHERIT".equals(change.mode());
        Integer value = change.value();
        if (reset ? value != null : !"SET".equals(change.mode()) || value == null || value < 0 || value > key.maximum)
            throw new IllegalArgumentException("Invalid configuration value");
        if (level == Level.STORE) security.requireOperationalStore(id);
        if (level == Level.BUSINESS) security.requireOperationalBusiness(id);
        if (jdbc.queryForList("SELECT id FROM " + level.table + " WHERE id=? FOR UPDATE", Long.class, id).isEmpty())
            throw new IllegalArgumentException("Unknown configuration target");
        authorize(level, id);
        var previous = engine.overrides(level.column, id).get(key);
        jdbc.update("DELETE FROM capability_setting WHERE " + level.column + "=? AND setting_key=?", id, key.name());
        if (!reset) jdbc.update("INSERT INTO capability_setting (" + level.column +
                ",setting_key,setting_value) VALUES (?,?,?)", id, key.name(), value);
        jdbc.update("""
            INSERT INTO audit_event(actor_user_id,business_id,store_id,action,resource_type,resource_id,outcome,detail)
            VALUES (?,?,?,'CAPABILITY_CHANGE',?,?,'SUCCESS',?)
            """, scope.getUserId(), level == Level.TYPE ? null : scope.getActiveBusinessId(),
                level == Level.STORE ? id : null, level.name(), id.toString(),
                key.name() + " " + previous + " -> " + value);
        return settings(level, id);
    }
}
