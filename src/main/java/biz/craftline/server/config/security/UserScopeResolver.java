package biz.craftline.server.config.security;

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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;


/**
 * Loads permissions and store/business scope from Membership (+ platform User roles).
 * JWT is identity only; EmployeeProfile is HR data and is not used for access.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserScopeResolver {

    private static final String ROLE_SYSTEM_ADMIN = "SYSTEM_ADMIN";
    private static final Set<String> BUSINESS_LEVEL_ROLES = Set.of(
            "BUSINESS_OWNER", "BUSINESS_ADMIN", "BUSINESS_MANAGER"
    );

    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;
    private final StoreRepository storeRepository;
    private final UserAllowedPermissionRepository allowedPermissionRepository;
    private final UserDeniedPermissionRepository deniedPermissionRepository;

    @Transactional(readOnly = true)
    public UserScopeContext resolve(String email, Long activeStoreId, Long activeBusinessId) {
        log.trace("[4-UserScopeResolver] ENTER: resolve email={} storeId={} businessId={}", email, activeStoreId, activeBusinessId);
        
        UserEntity user = userRepository.findByEmailWithRolesAndPermissions(email)
                .or(() -> userRepository.findByEmail(email))
                .orElseThrow(() -> {
                    log.error("[4-UserScopeResolver] ERROR: User not found in database: {}", email);
                    return new UsernameNotFoundException("User not found: " + email);
                });

        log.trace("[4-UserScopeResolver] FOUND: userId={} user_roles={}", user.getId(), 
            user.getRoles() != null ? user.getRoles().stream().map(RoleEntity::getName).toList() : "NONE");

        List<MembershipEntity> memberships = membershipRepository
                .findByUserIdAndStatus(user.getId(), MembershipEntity.STATUS_ACTIVE);

        log.trace("[4-UserScopeResolver] MEMBERSHIPS: count={}", memberships.size());

        boolean unrestricted = user.getRoles() != null && user.getRoles().stream()
                .map(RoleEntity::getName)
                .filter(Objects::nonNull)
                .anyMatch(ROLE_SYSTEM_ADMIN::equalsIgnoreCase);

        log.trace("[4-UserScopeResolver] UNRESTRICTED: {}", unrestricted);

        Long workspaceBusinessId = resolveWorkspaceBusiness(activeStoreId, activeBusinessId);

        // A store-only selection also narrows the membership permissions to its owning business.
        boolean needsSelection = !unrestricted && workspaceBusinessId == null && memberships.size() > 1;
        List<MembershipEntity> roleMemberships = needsSelection ? List.of() : memberships;
        if (!unrestricted && workspaceBusinessId != null) {
            roleMemberships = memberships.stream()
                    .filter(m -> Objects.equals(m.getBusinessId(), workspaceBusinessId))
                    .toList();
            if (roleMemberships.isEmpty()) {
                throw new AccessDeniedException("You do not have access to business: " + workspaceBusinessId);
            }
            if (activeStoreId != null && roleMemberships.stream().noneMatch(m -> grantsStore(m, activeStoreId))) {
                throw new AccessDeniedException("You do not have access to store: " + activeStoreId);
            }
        }

        Set<String> roleNames = new HashSet<>();
        if (user.getRoles() != null) {
            user.getRoles().stream()
                    .map(RoleEntity::getName)
                    .filter(Objects::nonNull)
                    .forEach(roleNames::add);
        }
        for (MembershipEntity m : roleMemberships) {
            if (m.getRoles() != null) {
                m.getRoles().stream()
                        .map(RoleEntity::getName)
                        .filter(Objects::nonNull)
                        .forEach(roleNames::add);
            }
        }

        Set<String> permissions = needsSelection ? Set.of() : buildPermissions(user, roleMemberships);
        if (needsSelection) {
            roleNames.clear();
        }

        List<Long> accessibleStoreIds;
        List<Long> accessibleBusinessIds;
        List<Long> workspaceStores = null;
        Set<Long> businessWideStoreBusinessIds = new HashSet<>();

        if (unrestricted) {
            accessibleStoreIds = null;
            accessibleBusinessIds = null;
        } else {
            accessibleBusinessIds = memberships.stream()
                    .map(MembershipEntity::getBusinessId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();

            // Discover all valid assignments, but authorize only stores belonging
            // to the membership supplying this request's permissions.
            Set<Long> storeIds = new java.util.LinkedHashSet<>();
            workspaceStores = List.of();
            for (MembershipEntity membership : memberships) {
                Long businessId = membership.getBusinessId();
                if (membership.getStoreScopes().isEmpty() && isBusinessLevel(membership)) {
                    businessWideStoreBusinessIds.add(businessId);
                }
                List<Long> assigned = storeRepository.findStoreIdsByBusiness(businessId).stream()
                        .filter(id -> grantsStore(membership, id)).toList();
                storeIds.addAll(assigned);
                if (roleMemberships.contains(membership)) {
                    workspaceStores = assigned;
                }
            }
            accessibleStoreIds = List.copyOf(storeIds);
        }

        List<Long> effectiveStoreIds = workspaceStores;
        List<Long> effectiveBusinessIds = accessibleBusinessIds;
        if (needsSelection) {
            effectiveBusinessIds = List.of();
        } else if (!unrestricted && workspaceBusinessId != null) {
            effectiveBusinessIds = List.of(workspaceBusinessId);
            if (activeStoreId != null) {
                effectiveStoreIds = List.of(activeStoreId);
            }
        }

        log.trace("[4-UserScopeResolver] RETURN: unrestricted={} roles={} perms_count={} stores={} businesses={}",
                unrestricted, roleNames, permissions.size(), accessibleStoreIds, accessibleBusinessIds);

        return UserScopeContext.builder()
                .userId(user.getId())
                .email(email)
                .roles(roleNames.stream().sorted().toList())
                .permissions(permissions)
                .accessibleStoreIds(accessibleStoreIds)
                .accessibleBusinessIds(accessibleBusinessIds)
                .businessWideStoreBusinessIds(businessWideStoreBusinessIds)
                .workspaceStoreIds(workspaceStores)
                .effectiveStoreIds(effectiveStoreIds)
                .effectiveBusinessIds(effectiveBusinessIds)
                .activeStoreId(activeStoreId)
                .activeBusinessId(workspaceBusinessId)
                .unrestricted(unrestricted)
                .build();
    }

    private Long resolveWorkspaceBusiness(Long storeId, Long businessId) {
        if (storeId == null) {
            return businessId;
        }
        Long owningBusinessId = storeRepository.findById(storeId)
                .map(StoreEntity::getBusiness)
                .map(business -> business.getId())
                .orElseThrow(() -> new AccessDeniedException("Selected store has no business"));
        if (businessId != null && !businessId.equals(owningBusinessId)) {
            throw new AccessDeniedException("Selected store does not belong to the selected business");
        }
        return owningBusinessId;
    }

    private boolean grantsStore(MembershipEntity membership, Long storeId) {
        Set<Long> scopes = membership.getStoreScopes();
        return scopes == null || scopes.isEmpty() ? isBusinessLevel(membership) : scopes.contains(storeId);
    }

    private boolean isBusinessLevel(MembershipEntity membership) {
        return membership.getRoles() != null && membership.getRoles().stream()
                .map(RoleEntity::getName)
                .filter(Objects::nonNull)
                .anyMatch(BUSINESS_LEVEL_ROLES::contains);
    }

    private Set<String> buildPermissions(UserEntity user, List<MembershipEntity> memberships) {
        Set<String> permissions = new HashSet<>();

        if (user.getRoles() != null) {
            user.getRoles().stream()
                    .filter(Objects::nonNull)
                    .flatMap(r -> r.getPermissions() == null ? java.util.stream.Stream.empty() : r.getPermissions().stream())
                    .map(PermissionEntity::getName)
                    .filter(Objects::nonNull)
                    .forEach(permissions::add);
        }

        for (MembershipEntity m : memberships) {
            if (m.getRoles() == null) continue;
            m.getRoles().stream()
                    .filter(Objects::nonNull)
                    .flatMap(r -> r.getPermissions() == null ? java.util.stream.Stream.empty() : r.getPermissions().stream())
                    .map(PermissionEntity::getName)
                    .filter(Objects::nonNull)
                    .forEach(permissions::add);
        }

        if (!memberships.isEmpty()) {
            for (MembershipEntity membership : memberships) {
                membership.getAllowedPermissions().stream().map(PermissionEntity::getName).forEach(permissions::add);
            }
            for (MembershipEntity membership : memberships) {
                membership.getDeniedPermissions().stream().map(PermissionEntity::getName).forEach(permissions::remove);
            }
            return permissions;
        }

        List<UserAllowedPermissionEntity> allowed = allowedPermissionRepository.findByUserId(user.getId());
        if (allowed != null) {
            allowed.stream()
                    .map(UserAllowedPermissionEntity::getPermission)
                    .filter(Objects::nonNull)
                    .map(PermissionEntity::getName)
                    .forEach(permissions::add);
        }

        List<UserDeniedPermissionEntity> denied = deniedPermissionRepository.findByUserId(user.getId());
        if (denied != null) {
            denied.stream()
                    .map(UserDeniedPermissionEntity::getPermission)
                    .filter(Objects::nonNull)
                    .map(PermissionEntity::getName)
                    .forEach(permissions::remove);
        }

        return permissions;
    }
}
