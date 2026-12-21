package biz.craftline.server.config.security;

import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.PermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserAllowedPermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserDeniedPermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.UserAllowedPermissionRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserDeniedPermissionRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserScopeResolverTest {

    @Mock private UserRepository userRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private UserAllowedPermissionRepository allowedPermissionRepository;
    @Mock private UserDeniedPermissionRepository deniedPermissionRepository;

    @InjectMocks
    private UserScopeResolver resolver;

    private UserEntity user;

    @BeforeEach
    void setUp() {
        user = new UserEntity();
        user.setId(5L);
        user.setEmail("user@test.com");
        user.setRoles(new HashSet<>());
    }

    private RoleEntity role(String name, String... permissions) {
        RoleEntity role = new RoleEntity();
        role.setName(name);
        Set<PermissionEntity> perms = new HashSet<>();
        for (String p : permissions) {
            PermissionEntity pe = new PermissionEntity(p);
            perms.add(pe);
        }
        role.setPermissions(perms);
        return role;
    }

    private void storeBelongsTo(long storeId, long businessId) {
        when(storeRepository.findById(storeId)).thenReturn(Optional.of(StoreEntity.builder()
                .id(storeId).business(BusinessEntity.builder().id(businessId).build()).build()));
    }

    @Test
    void resolve_throwsWhenUserNotFound() {
        when(userRepository.findByEmailWithRolesAndPermissions("missing@test.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("missing@test.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> resolver.resolve("missing@test.com", null, null));
    }

    @Test
    void systemAdmin_isUnrestricted() {
        user.getRoles().add(role("SYSTEM_ADMIN", "store.read"));
        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE)).thenReturn(List.of());

        storeBelongsTo(999L, 888L);
        UserScopeContext ctx = resolver.resolve("user@test.com", 999L, 888L);

        assertTrue(ctx.isUnrestricted());
        assertNull(ctx.getAccessibleStoreIds());
        assertNull(ctx.getAccessibleBusinessIds());
        assertNull(ctx.getEffectiveStoreIds());
        assertNull(ctx.getEffectiveBusinessIds());
        assertTrue(ctx.getRoles().contains("SYSTEM_ADMIN"));
        assertTrue(ctx.getPermissions().contains("store.read"));
    }

    @Test
    void membership_withStoreScopes() {
        RoleEntity storeMgr = role("STORE_MANAGER", "store.read");
        MembershipEntity membership = MembershipEntity.builder()
                .id(1L)
                .userId(5L)
                .businessId(10L)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(Set.of(storeMgr))
                .storeScopes(Set.of(1L, 2L))
                .build();

        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(membership));

        when(storeRepository.findStoreIdsByBusiness(10L)).thenReturn(List.of(1L, 2L));
        storeBelongsTo(1L, 10L);
        UserScopeContext ctx = resolver.resolve("user@test.com", 1L, 10L);

        assertFalse(ctx.isUnrestricted());
        assertEquals(List.of(10L), ctx.getAccessibleBusinessIds());
        assertTrue(ctx.getAccessibleStoreIds().containsAll(List.of(1L, 2L)));
        assertEquals(List.of(1L), ctx.getEffectiveStoreIds());
        assertEquals(List.of(10L), ctx.getEffectiveBusinessIds());
        assertTrue(ctx.getRoles().contains("STORE_MANAGER"));
        assertTrue(ctx.getPermissions().contains("store.read"));
    }

    @Test
    void businessLevel_emptyScopes_loadsAllStores() {
        RoleEntity owner = role("BUSINESS_OWNER", "business.read");
        MembershipEntity membership = MembershipEntity.builder()
                .id(1L)
                .userId(5L)
                .businessId(10L)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(Set.of(owner))
                .storeScopes(Set.of())
                .build();


        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(membership));
        when(storeRepository.findStoreIdsByBusiness(10L)).thenReturn(List.of(11L, 12L));

        UserScopeContext ctx = resolver.resolve("user@test.com", null, null);

        assertEquals(Set.of(11L, 12L), Set.copyOf(ctx.getAccessibleStoreIds()));
        assertEquals(List.of(10L), ctx.getAccessibleBusinessIds());
        assertTrue(ctx.getRoles().contains("BUSINESS_OWNER"));
    }

    @Test
    void allowedAndDeniedPermissionOverlays() {
        RoleEntity storeMgr = role("STORE_MANAGER", "store.read", "order.read");
        MembershipEntity membership = MembershipEntity.builder()
                .id(1L)
                .userId(5L)
                .businessId(10L)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(Set.of(storeMgr))
                .storeScopes(Set.of(1L))
                .build();

        PermissionEntity extra = new PermissionEntity("customer.create");
        membership.getAllowedPermissions().add(extra);

        PermissionEntity deny = new PermissionEntity("order.read");
        membership.getDeniedPermissions().add(deny);

        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(membership));

        UserScopeContext ctx = resolver.resolve("user@test.com", null, null);

        assertTrue(ctx.getPermissions().contains("store.read"));
        assertTrue(ctx.getPermissions().contains("customer.create"));
        assertFalse(ctx.getPermissions().contains("order.read"));
    }

    @Test
    void activeBusiness_withoutMembership_throws() {
        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE)).thenReturn(List.of());

        assertThrows(AccessDeniedException.class,
                () -> resolver.resolve("user@test.com", null, 99L));
    }

    @Test
    void activeStore_notInScope_throws() {
        RoleEntity storeMgr = role("STORE_MANAGER", "store.read");
        MembershipEntity membership = MembershipEntity.builder()
                .id(1L)
                .userId(5L)
                .businessId(10L)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(Set.of(storeMgr))
                .storeScopes(Set.of(1L))
                .build();

        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(membership));
        storeBelongsTo(99L, 10L);

        assertThrows(AccessDeniedException.class,
                () -> resolver.resolve("user@test.com", 99L, null));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsStoreAndBusinessMismatchEvenWhenBothAreAccessible(boolean admin) {
        if (admin) user.getRoles().add(role("SYSTEM_ADMIN"));
        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE)).thenReturn(List.of(
                MembershipEntity.builder().businessId(10L).storeScopes(Set.of(1L)).build(),
                MembershipEntity.builder().businessId(20L).storeScopes(Set.of(2L)).build()));
        storeBelongsTo(2L, 20L);

        assertThrows(AccessDeniedException.class, () -> resolver.resolve("user@test.com", 2L, 10L));
    }

    @Test
    void storeOnlyScopesMembershipPermissionsToOwningBusiness() {
        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE)).thenReturn(List.of(
                MembershipEntity.builder().businessId(10L).storeScopes(Set.of(1L))
                        .roles(Set.of(role("BUSINESS_OWNER", "user.create"))).build(),
                MembershipEntity.builder().businessId(20L).storeScopes(Set.of(2L))
                        .roles(Set.of(role("CASHIER", "order.create"))).build()));
        storeBelongsTo(2L, 20L);

        when(storeRepository.findStoreIdsByBusiness(10L)).thenReturn(List.of(1L));
        when(storeRepository.findStoreIdsByBusiness(20L)).thenReturn(List.of(2L));
        UserScopeContext context = resolver.resolve("user@test.com", 2L, null);

        assertEquals(20L, context.getActiveBusinessId());
        assertEquals(List.of(20L), context.getEffectiveBusinessIds());
        assertEquals(List.of(2L), context.getEffectiveStoreIds());
        assertEquals(Set.of(1L, 2L), Set.copyOf(context.getAccessibleStoreIds()));
        assertEquals(Set.of("order.create"), context.getPermissions());
    }

    @Test
    void legacyStoreAssignmentInOtherBusinessDoesNotAuthorizeSelectedStore() {
        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE)).thenReturn(List.of(
                MembershipEntity.builder().businessId(10L).storeScopes(Set.of(2L)).build(),
                MembershipEntity.builder().businessId(20L).storeScopes(Set.of(3L)).build()));
        storeBelongsTo(2L, 20L);

        assertThrows(AccessDeniedException.class, () -> resolver.resolve("user@test.com", 2L, null));
    }

    @Test
    void activeBusinessId_filtersEffectiveStores() {
        RoleEntity storeMgr = role("STORE_MANAGER", "store.read");
        MembershipEntity membership = MembershipEntity.builder()
                .id(1L)
                .userId(5L)
                .businessId(10L)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(Set.of(storeMgr))
                .storeScopes(Set.of(1L, 2L, 3L))
                .build();


        when(userRepository.findByEmailWithRolesAndPermissions("user@test.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(membership));
        when(storeRepository.findStoreIdsByBusiness(eq(10L))).thenReturn(List.of(1L, 2L));

        UserScopeContext ctx = resolver.resolve("user@test.com", null, 10L);

        assertEquals(Set.of(1L, 2L), Set.copyOf(ctx.getEffectiveStoreIds()));
        assertEquals(List.of(10L), ctx.getEffectiveBusinessIds());
    }

    @Test
    void multipleMembershipsRequireSelectionAndKeepOverridesLocal() {
        var manager = MembershipEntity.builder().businessId(10L).storeScopes(Set.of(1L))
                .roles(Set.of(role("STORE_MANAGER", "inventory.read", "user.read")))
                .deniedPermissions(Set.of(new PermissionEntity("inventory.read"))).build();
        var cashier = MembershipEntity.builder().businessId(20L).storeScopes(Set.of(2L))
                .roles(Set.of(role("CASHIER", "order.read")))
                .allowedPermissions(Set.of(new PermissionEntity("inventory.read"))).build();
        when(userRepository.findByEmailWithRolesAndPermissions(user.getEmail())).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdAndStatus(5L, MembershipEntity.STATUS_ACTIVE))
                .thenReturn(List.of(manager, cashier));
        when(storeRepository.findStoreIdsByBusiness(10L)).thenReturn(List.of(1L));
        when(storeRepository.findStoreIdsByBusiness(20L)).thenReturn(List.of(2L));

        var discovery = resolver.resolve(user.getEmail(), null, null);
        assertEquals(List.of(10L, 20L), discovery.getAccessibleBusinessIds());
        assertTrue(discovery.getEffectiveBusinessIds().isEmpty());
        assertTrue(discovery.getEffectiveStoreIds().isEmpty());
        assertTrue(discovery.getRoles().isEmpty());
        assertTrue(discovery.getPermissions().isEmpty());
        assertFalse(discovery.canAccessStore(1L));
        assertFalse(discovery.canAccessBusiness(20L));

        var a = resolver.resolve(user.getEmail(), null, 10L);
        assertEquals(Set.of("user.read"), a.getPermissions());
        assertTrue(a.canAccessStore(1L));
        assertFalse(a.canAccessStore(2L));
        assertFalse(a.canAccessBusiness(20L));
        var b = resolver.resolve(user.getEmail(), null, 20L);
        assertEquals(Set.of("order.read", "inventory.read"), b.getPermissions());
        assertFalse(b.canAccessStore(1L));
        assertTrue(b.canAccessStore(2L));
        assertFalse(b.canAccessBusiness(10L));
    }
}
