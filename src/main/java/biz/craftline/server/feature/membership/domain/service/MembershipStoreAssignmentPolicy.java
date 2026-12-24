package biz.craftline.server.feature.membership.domain.service;

import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;

import java.util.Collection;

public final class MembershipStoreAssignmentPolicy {
    private MembershipStoreAssignmentPolicy() {}

    public static boolean requiresSelectedStores(Collection<RoleEntity> roles) {
        return roles != null && roles.stream().anyMatch(role ->
                "STORE_MANAGER".equalsIgnoreCase(role.getName())
                        || "STORE_ADMIN".equalsIgnoreCase(role.getName())
                        || "CASHIER".equalsIgnoreCase(role.getName()));
    }

    public static void validate(Collection<RoleEntity> roles, Collection<Long> storeIds) {
        if ((storeIds == null || storeIds.isEmpty()) && requiresSelectedStores(roles)) {
            throw new IllegalArgumentException("Store Managers, Store Admins and Cashiers must be assigned at least one store.");
        }
    }
}
