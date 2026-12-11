package biz.craftline.server.config.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Component
@RequiredArgsConstructor
public class BusinessActionAuthorization {
    private final UserScopeResolver scopeResolver;

    public void requirePlatformAdmin() {
        UserScopeContext actor = UserScopeContextHolder.get();
        if (actor == null || !actor.isUnrestricted()) {
            throw new AccessDeniedException("Only a platform administrator can create businesses");
        }
    }

    public void require(Long businessId, String permission) {
        requireAny(businessId, permission);
    }

    public void requireAny(Long businessId, String... permissions) {
        UserScopeContext actor = UserScopeContextHolder.get();
        if (actor == null) {
            throw new AccessDeniedException("Authenticated workspace context is required");
        }
        if (actor.isUnrestricted()) {
            return;
        }
        if (businessId == null) {
            throw new AccessDeniedException("A target business is required");
        }
        UserScopeContext targetScope = businessId.equals(actor.getActiveBusinessId())
                ? actor
                : scopeResolver.resolve(actor.getEmail(), null, businessId);
        if (!targetScope.canAccessBusiness(businessId)
                || Arrays.stream(permissions).noneMatch(targetScope::hasPermission)) {
            throw new AccessDeniedException("Action is not permitted in the target business");
        }
    }
}
