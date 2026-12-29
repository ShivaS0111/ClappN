package biz.craftline.server.feature.capability;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import biz.craftline.server.feature.businessstore.domain.model.StoreSetup;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StoreCapabilitySetup {
    private final JdbcTemplate jdbc;

    public Map<String, Integer> overrides(Long storeId) {
        Map<String, Integer> values = new java.util.LinkedHashMap<>();
        if (storeId == null) return values;
        jdbc.query("SELECT setting_key, setting_value FROM capability_setting WHERE store_id=?",
                rs -> { values.put(rs.getString(1), rs.getInt(2)); }, storeId);
        return values;
    }

    public void apply(Long storeId, Store store) {
        Map<Capability, Integer> planned = StoreSetup.plan(store);
        Map<Capability, Integer> previous = current(storeId);
        UserScopeContext scope = UserScopeContextHolder.require();
        for (Map.Entry<Capability, Integer> entry : planned.entrySet()) {
            Capability key = entry.getKey();
            Integer value = entry.getValue();
            Integer before = previous.get(key);
            if (java.util.Objects.equals(before, value)) continue;
            jdbc.update("DELETE FROM capability_setting WHERE store_id=? AND setting_key=?", storeId, key.name());
            if (value != null) {
                jdbc.update("INSERT INTO capability_setting (store_id, setting_key, setting_value) VALUES (?,?,?)",
                        storeId, key.name(), value);
            }
            jdbc.update("""
                INSERT INTO audit_event(actor_user_id,business_id,store_id,action,resource_type,resource_id,outcome,detail)
                VALUES (?,?,?,'CAPABILITY_CHANGE',?,?,'SUCCESS',?)
                """, scope.getUserId(), scope.getActiveBusinessId(), storeId, "STORE", storeId.toString(),
                    key.name() + " " + before + " -> " + value);
        }
    }

    private Map<Capability, Integer> current(Long storeId) {
        Map<Capability, Integer> values = new EnumMap<>(Capability.class);
        jdbc.query("SELECT setting_key, setting_value FROM capability_setting WHERE store_id=?", rs -> {
            values.put(Capability.valueOf(rs.getString(1)), rs.getInt(2));
        }, storeId);
        return values;
    }
}
