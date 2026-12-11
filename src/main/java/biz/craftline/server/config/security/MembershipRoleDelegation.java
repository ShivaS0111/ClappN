package biz.craftline.server.config.security;

import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MembershipRoleDelegation {
    private final UserScopeResolver scopeResolver;
    private final MembershipRepository membershipRepository;

    public void validate(Long businessId, RoleEntity role) {
        if ("SYSTEM_ADMIN".equalsIgnoreCase(role.getName())) {
            throw new AccessDeniedException("Platform administrator is an account role");
        }
        UserScopeContext actor = UserScopeContextHolder.require();
        if (actor.isUnrestricted()) {
            return;
        }
        if ("BUSINESS_OWNER".equalsIgnoreCase(role.getName())) {
            throw new AccessDeniedException("Only a platform administrator can grant business ownership");
        }
        boolean ownsBusiness = membershipRepository.findByUserIdAndBusinessId(actor.getUserId(), businessId)
                .filter(membership -> MembershipEntity.STATUS_ACTIVE.equals(membership.getStatus()))
                .stream().flatMap(membership -> membership.getRoles().stream())
                .anyMatch(assigned -> "BUSINESS_OWNER".equalsIgnoreCase(assigned.getName()));
        if (!ownsBusiness) {
            throw new AccessDeniedException("Only business owners can delegate staff roles in this business");
        }
        UserScopeContext businessScope = scopeResolver.resolve(actor.getEmail(), null, businessId);
        if (!businessScope.canAccessBusiness(businessId)
                || role.getPermissions().stream().anyMatch(permission -> !businessScope.hasPermission(permission.getName()))) {
            throw new AccessDeniedException("Role cannot be delegated in this business");
        }
    }
}
