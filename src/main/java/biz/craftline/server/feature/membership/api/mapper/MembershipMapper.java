package biz.craftline.server.feature.membership.api.mapper;

import biz.craftline.server.feature.membership.api.dto.MembershipHistoryResponse;
import biz.craftline.server.feature.membership.api.dto.MembershipRequest;
import biz.craftline.server.feature.membership.api.dto.MembershipResponse;
import biz.craftline.server.feature.membership.domain.model.Membership;
import biz.craftline.server.feature.membership.domain.service.MembershipHistoryService;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileHistoryEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipRoleAssignmentHistoryEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipStatusHistoryEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;

import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

public final class MembershipMapper {

    private MembershipMapper() {}

    public static Membership fromEntity(MembershipEntity entity) {
        Membership m = new Membership();
        m.setId(entity.getId());
        m.setUserId(entity.getUserId());
        m.setBusinessId(entity.getBusinessId());
        m.setStatus(entity.getStatus());
        if (entity.getRoles() != null) {
            m.setRoleIds(entity.getRoles().stream()
                    .map(RoleEntity::getId)
                    .collect(Collectors.toCollection(HashSet::new)));
        }
        if (entity.getStoreScopes() != null) {
            m.setStoreIds(new HashSet<>(entity.getStoreScopes()));
        }
        return m;
    }

    public static MembershipResponse toResponse(Membership m) {
        MembershipResponse r = new MembershipResponse();
        r.setId(m.getId());
        r.setUserId(m.getUserId());
        r.setBusinessId(m.getBusinessId());
        r.setStatus(m.getStatus());
        r.setRoleIds(m.getRoleIds());
        r.setStoreIds(m.getStoreIds());
        return r;
    }

    public static Membership toDomain(MembershipRequest req) {
        Membership m = new Membership();
        m.setUserId(req.getUserId());
        m.setBusinessId(req.getBusinessId());
        m.setStatus(req.getStatus());
        // Null leaves an assignment unchanged. An empty set explicitly clears it.
        m.setRoleIds(req.getRoleIds() == null ? null : new HashSet<>(req.getRoleIds()));
        m.setStoreIds(req.getStoreIds() == null ? null : new HashSet<>(req.getStoreIds()));
        return m;
    }

    public static MembershipHistoryResponse toHistoryResponse(
            Long membershipId,
            List<MembershipStatusHistoryEntity> statusHistory,
            List<MembershipRoleAssignmentHistoryEntity> roleAssignmentHistory) {
        return toHistoryResponse(membershipId, statusHistory, roleAssignmentHistory, List.of(),
                MembershipHistoryService.deriveEmploymentPeriods(statusHistory));
    }

    public static MembershipHistoryResponse toHistoryResponse(
            Long membershipId,
            List<MembershipStatusHistoryEntity> statusHistory,
            List<MembershipRoleAssignmentHistoryEntity> roleAssignmentHistory,
            List<EmployeeProfileHistoryEntity> profileHistory,
            List<MembershipHistoryService.EmploymentPeriod> employmentPeriods) {
        MembershipHistoryResponse response = new MembershipHistoryResponse();
        response.setMembershipId(membershipId);
        response.setStatusHistory(statusHistory == null ? List.of() : statusHistory.stream()
                .map(h -> new MembershipHistoryResponse.StatusChange(
                        h.getOldStatus(), h.getNewStatus(), h.getChangedByUserId(),
                        h.getReason(), h.getChangedAt()))
                .collect(Collectors.toList()));
        response.setRoleAssignmentHistory(roleAssignmentHistory == null ? List.of() : roleAssignmentHistory.stream()
                .map(h -> new MembershipHistoryResponse.RoleAssignmentChange(
                        h.getScope(), h.getStoreId(), h.getRoleId(), h.getRoleName(),
                        h.getValidFrom(), h.getValidTo(), h.getChangedByUserId(), h.getChangedAt()))
                .collect(Collectors.toList()));
        response.setProfileHistory(profileHistory == null ? List.of() : profileHistory.stream()
                .map(h -> new MembershipHistoryResponse.ProfileChange(
                        h.getFieldName(), h.getOldValue(), h.getNewValue(),
                        h.getChangedByUserId(), h.getChangedAt()))
                .collect(Collectors.toList()));
        response.setEmploymentPeriods(employmentPeriods == null ? List.of() : employmentPeriods.stream()
                .map(p -> new MembershipHistoryResponse.EmploymentPeriod(
                        p.startedAt(), p.endedAt(), p.startStatus(), p.endStatus()))
                .collect(Collectors.toList()));
        return response;
    }
}
