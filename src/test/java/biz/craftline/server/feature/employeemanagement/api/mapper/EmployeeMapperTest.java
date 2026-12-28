package biz.craftline.server.feature.employeemanagement.api.mapper;

import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EmployeeMapperTest {

    private static RoleEntity role(long id, String name) {
        RoleEntity role = new RoleEntity();
        role.setId(id);
        role.setName(name);
        return role;
    }

    @Test
    void roleNamesFollowRoleIdOrder() {
        MembershipEntity membership = MembershipEntity.builder().id(1L).userId(2L).businessId(3L)
                .roles(new HashSet<>(Set.of(role(9L, "CASHIER"), role(4L, "STORE_MANAGER"))))
                .storeScopes(new HashSet<>(Set.of(5L, 6L)))
                .build();

        var response = EmployeeMapper.toScopedListResponse(EmployeeMapper.fromMembership(membership), List.of(5L));

        assertEquals(List.of(4L, 9L), response.getRoleIds());
        assertEquals(List.of("STORE_MANAGER", "CASHIER"), response.getRoleNames());
        assertEquals(List.of(5L), response.getStoreIds());
    }
}
