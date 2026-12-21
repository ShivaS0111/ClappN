package biz.craftline.server.config.security;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Objects;

/** Additional write checks after normal permission and tenant authorization. */
@Component
@RequiredArgsConstructor
class OperationalAccess {
    private final JdbcTemplate jdbc;

    void check(Long businessId, Long storeId) {
        var scope = UserScopeContextHolder.get();
        if (scope != null) {
            if (scope.getActiveStoreId() != null && !Objects.equals(scope.getActiveStoreId(), storeId)) {
                checkStore(scope.getActiveStoreId(), scope);
            } else if (scope.getActiveBusinessId() != null && storeId == null
                    && !Objects.equals(scope.getActiveBusinessId(), businessId)) {
                checkBusiness(scope.getActiveBusinessId(), scope);
            }
        }
        if (storeId != null) checkStore(storeId, scope);
        else if (businessId != null) checkBusiness(businessId, scope);
        else throw new IllegalArgumentException("An active business or store is required");
    }

    private void checkStore(Long id, UserScopeContext scope) {
        var owners = jdbc.queryForList(
                "SELECT business_id FROM store WHERE id = ? AND status = 1 LOCK IN SHARE MODE", Long.class, id);
        if (owners.isEmpty() || owners.get(0) == null) {
            throw new IllegalStateException("Store is inactive or unavailable. Select an active store.");
        }
        checkBusiness(owners.get(0), scope);
    }

    private void checkBusiness(Long id, UserScopeContext scope) {
        if (jdbc.queryForList("SELECT id FROM business WHERE id = ? AND status = 1 LOCK IN SHARE MODE",
                Long.class, id).isEmpty()) {
            throw new IllegalStateException("Business is inactive or unavailable. Select an active business.");
        }
        if (scope != null && !scope.isUnrestricted() && jdbc.queryForList(
                "SELECT id FROM membership WHERE business_id = ? AND user_id = ? AND status = 'ACTIVE' LOCK IN SHARE MODE",
                Long.class, id, scope.getUserId()).isEmpty()) {
            throw new AccessDeniedException("Active business membership required");
        }
    }

    // Brands and categories are shared and have no store or business foreign key.
    void checkCatalogWorkspace() {
        var scope = UserScopeContextHolder.require();
        if (scope.getActiveStoreId() != null || scope.getActiveBusinessId() != null) {
            check(scope.getActiveBusinessId(), scope.getActiveStoreId());
        } else if (!scope.isUnrestricted()) {
            var businesses = scope.getAccessibleBusinessIds();
            if (businesses == null || businesses.size() != 1) {
                throw new AccessDeniedException("Select an active business before changing the catalog");
            }
            checkBusiness(businesses.get(0), scope);
        }
    }

    void checkStaff(Long storeId, Long staffId) {
        if (staffId == null) return;
        var match = jdbc.queryForList("""
                SELECT m.id FROM membership m JOIN store s ON s.business_id = m.business_id
                JOIN user u ON m.user_id = u.id
                WHERE s.id = ? AND m.id = ? AND m.status = 'ACTIVE' AND u.enabled AND u.account_non_locked
                  AND u.account_non_expired AND u.credentials_non_expired
                  AND (EXISTS (SELECT 1 FROM membership_store_scope x WHERE x.membership_id = m.id AND x.store_id = s.id)
                    OR (NOT EXISTS (SELECT 1 FROM membership_store_scope x WHERE x.membership_id = m.id)
                      AND EXISTS (SELECT 1 FROM membership_role mr JOIN role r ON r.id = mr.role_id
                        WHERE mr.membership_id = m.id AND r.name IN ('BUSINESS_OWNER','BUSINESS_ADMIN','BUSINESS_MANAGER'))))
                LOCK IN SHARE MODE
                """, Long.class, storeId, staffId);
        if (match.isEmpty()) throw new IllegalArgumentException("Choose an active employee assigned to this store");
    }
}
