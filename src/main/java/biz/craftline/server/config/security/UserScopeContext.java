package biz.craftline.server.config.security;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Set;

/**
 * Per-request authorization scope resolved from the database (not JWT claims).
 * Built once per request and reused by all services.
 */
@Getter
@Builder
public class UserScopeContext {

    private final Long userId;
    private final String email;
    private final List<String> roles;
    private final Set<String> permissions;

    /** Full capability — null = unrestricted (SYSTEM_ADMIN). Used for workspace selection. */
    private final List<Long> accessibleStoreIds;

    /** Full capability — null = unrestricted (SYSTEM_ADMIN). Used for workspace selection. */
    private final List<Long> accessibleBusinessIds;

    @Builder.Default
    private final Set<Long> businessWideStoreBusinessIds = Set.of();

    /**
     * Store IDs for list queries this request (active store / business narrowing applied).
     * null = unrestricted.
     */
    private final List<Long> effectiveStoreIds;

    /**
     * Business IDs for list queries this request.
     * null = unrestricted.
     */
    private final List<Long> effectiveBusinessIds;

    private final List<Long> workspaceStoreIds;
    private final Long activeStoreId;
    private final Long activeBusinessId;
    private final boolean unrestricted;

    public boolean hasPermission(String permission) {
        if (permission == null || permission.isBlank()) {
            return false;
        }
        // SYSTEM_ADMIN (and any unrestricted principal) bypasses permission catalog checks
        if (unrestricted) {
            return true;
        }
        return permissions != null && permissions.contains(permission);
    }

    public boolean hasRole(String roleName) {
        return roles != null && roles.stream().anyMatch(r -> r.equalsIgnoreCase(roleName));
    }

    public boolean canAccessStore(Long storeId) {
        if (storeId == null || unrestricted) {
            return true;
        }
        var stores = workspaceStoreIds != null ? workspaceStoreIds : accessibleStoreIds;
        return stores != null && stores.contains(storeId);
    }

    public boolean canAccessBusiness(Long businessId) {
        if (businessId == null || unrestricted) {
            return true;
        }
        var businesses = effectiveBusinessIds != null ? effectiveBusinessIds : accessibleBusinessIds;
        return businesses != null && businesses.contains(businessId);
    }

    public boolean canAccessBusinessWideStores(Long businessId) {
        return unrestricted || (canAccessBusiness(businessId) && businessWideStoreBusinessIds.contains(businessId));
    }
}
