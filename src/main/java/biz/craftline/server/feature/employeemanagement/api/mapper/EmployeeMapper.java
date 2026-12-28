package biz.craftline.server.feature.employeemanagement.api.mapper;

import biz.craftline.server.feature.employeemanagement.api.dto.EmployeeRequest;
import biz.craftline.server.feature.employeemanagement.api.dto.EmployeeResponse;
import biz.craftline.server.feature.employeemanagement.domain.model.Employee;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;

import java.util.List;
import java.util.Objects;

public class EmployeeMapper {

    public static Employee fromMembership(MembershipEntity membership) {
        Employee employee = new Employee();
        employee.setId(membership.getId());
        employee.setUserId(membership.getUserId());
        employee.setBusinessId(membership.getBusinessId());
        employee.setStatus(membership.getStatus());

        var roles = membership.getRoles();
        var stores = membership.getStoreScopes();
        employee.setRoleIds(roles == null ? List.of() : roles.stream().map(RoleEntity::getId)
                .filter(Objects::nonNull).sorted().toList());
        employee.setRoleNames(roles == null ? List.of() : roles.stream()
                .filter(role -> role.getId() != null)
                .sorted(java.util.Comparator.comparing(RoleEntity::getId))
                .map(RoleEntity::getName).toList());
        employee.setStoreIds(stores == null ? List.of() : stores.stream()
                .filter(Objects::nonNull).sorted().toList());
        employee.getRoleIds().stream().findFirst().ifPresent(employee::setRoleId);
        employee.getStoreIds().stream().findFirst().ifPresent(employee::setStoreId);

        EmployeeProfileEntity profile = membership.getProfile();
        if (profile != null) {
            employee.setEmployeeCode(profile.getEmployeeNumber());
            employee.setJoinDate(profile.getHireDate());
            employee.setJobTitle(profile.getJobTitle());
            employee.setName(profile.getName());
            employee.setFirstName(profile.getFirstName());
            employee.setLastName(profile.getLastName());
            employee.setSurName(profile.getSurName());
            employee.setEmail(profile.getEmail());
            employee.setPhone(profile.getPhone());
            employee.setLeaveDate(profile.getLeaveDate());
            if (profile.getUserId() != null) {
                employee.setUserId(profile.getUserId());
            }
        }
        return employee;
    }

    public static EmployeeResponse toResponse(Employee employee) {
        EmployeeResponse resp = new EmployeeResponse();
        resp.setId(employee.getId());
        resp.setEmployeeCode(employee.getEmployeeCode());
        resp.setName(employee.getName());
        resp.setFirstName(employee.getFirstName());
        resp.setLastName(employee.getLastName());
        resp.setSurName(employee.getSurName());
        resp.setUserId(employee.getUserId());
        resp.setRoleId(employee.getRoleId());
        resp.setRoleNames(employee.getRoleNames());
        resp.setStoreId(employee.getStoreId());
        resp.setBusinessId(employee.getBusinessId());
        resp.setEmail(employee.getEmail());
        resp.setPhone(employee.getPhone());
        resp.setJoinDate(employee.getJoinDate());
        resp.setLeaveDate(employee.getLeaveDate());
        resp.setJobTitle(employee.getJobTitle());
        resp.setStatus(employee.getStatus());
        return resp;
    }

    public static EmployeeResponse toScopedListResponse(Employee employee, List<Long> accessibleStores) {
        EmployeeResponse response = toResponse(employee);
        List<Long> stores = employee.getStoreIds();
        response.setRoleIds(employee.getRoleIds());
        if (stores != null) {
            response.setBusinessWide(stores.isEmpty());
            response.setStoreIds(accessibleStores == null ? stores : stores.stream()
                    .filter(accessibleStores::contains).toList());
        }
        return response;
    }

    public static Employee toDomain(EmployeeRequest req) {
        Employee employee = new Employee();
        employee.setEmployeeCode(req.getEmployeeCode());
        employee.setName(req.getName());
        employee.setFirstName(req.getFirstName());
        employee.setLastName(req.getLastName());
        employee.setSurName(req.getSurName());
        employee.setUserId(req.getUserId());
        employee.setRoleId(req.getRoleId());
        employee.setStoreId(req.getStoreId());
        employee.setStoreIds(req.getStoreIds());
        employee.setBusinessId(req.getBusinessId());
        employee.setEmail(req.getEmail());
        employee.setPhone(req.getPhone());
        employee.setJoinDate(req.getJoinDate());
        employee.setLeaveDate(req.getLeaveDate());
        employee.setJobTitle(req.getJobTitle());
        employee.setStatus(req.getStatus());
        return employee;
    }
}
