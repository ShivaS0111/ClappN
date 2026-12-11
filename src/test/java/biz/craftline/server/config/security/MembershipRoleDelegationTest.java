package biz.craftline.server.config.security;

import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.PermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MembershipRoleDelegationTest {
    private final UserScopeResolver scopeResolver = mock(UserScopeResolver.class);
    private final MembershipRepository memberships = mock(MembershipRepository.class);
    private final MembershipRoleDelegation delegation = new MembershipRoleDelegation(scopeResolver, memberships);

    @AfterEach
    void clearScope() {
        UserScopeContextHolder.clear();
    }

    @Test
    void ownerCanDelegateOnlyPermissionsHeldInTheDestinationBusiness() {
        UserScopeContextHolder.set(UserScopeContext.builder().userId(1L).email("owner@example.test")
                .permissions(Set.of("order.read", "order.update")).build());
        when(memberships.findByUserIdAndBusinessId(1L, 10L)).thenReturn(Optional.of(MembershipEntity.builder()
                .status(MembershipEntity.STATUS_ACTIVE).roles(Set.of(role("BUSINESS_OWNER"))).build()));
        when(scopeResolver.resolve("owner@example.test", null, 10L)).thenReturn(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(10L)).permissions(Set.of("order.read")).build());

        assertDoesNotThrow(() -> delegation.validate(10L, role("STAFF", "order.read")));
        assertThrows(AccessDeniedException.class, () -> delegation.validate(10L, role("STAFF", "order.update")));
        assertThrows(AccessDeniedException.class, () -> delegation.validate(20L, role("STAFF", "order.read")));
        assertThrows(AccessDeniedException.class, () -> delegation.validate(10L, role("BUSINESS_OWNER")));
    }

    @Test
    void platformAdministratorCanGrantOwnershipButCannotGrantPlatformRoleThroughMembership() {
        UserScopeContextHolder.set(UserScopeContext.builder().unrestricted(true).build());

        assertDoesNotThrow(() -> delegation.validate(10L, role("BUSINESS_OWNER")));
        assertThrows(AccessDeniedException.class, () -> delegation.validate(10L, role("SYSTEM_ADMIN")));
    }

    private RoleEntity role(String name, String... permissions) {
        RoleEntity role = new RoleEntity();
        role.setName(name);
        for (String permissionName : permissions) {
            PermissionEntity permission = new PermissionEntity();
            permission.setName(permissionName);
            role.getPermissions().add(permission);
        }
        return role;
    }
}
