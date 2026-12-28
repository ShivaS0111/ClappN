package biz.craftline.server.feature.usermanagement.api.controller;

import biz.craftline.server.feature.capability.*;
import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.usermanagement.api.dto.MeContextResponse;
import biz.craftline.server.feature.usermanagement.api.dto.MeContextResponse.WorkspaceOption;
import biz.craftline.server.util.APIResponse;
import io.swagger.v3.oas.annotations.Operation;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight endpoint exposing the current request's user/store/business scope.
 * Requires authentication; scope is resolved from DB by UserScopeFilter.
 */
@RestController
@RequestMapping("/api/me")
@Slf4j
@RequiredArgsConstructor
public class MeContextController {
    private final NamedParameterJdbcTemplate jdbc;
    private final CapabilityEngine capabilities;

    private List<WorkspaceOption> workspaceBusinesses(UserScopeContext scope) {
        List<Long> ids = scope.getAccessibleBusinessIds();
        if (!scope.isUnrestricted() && (ids == null || ids.isEmpty())) return List.of();
        String sql = "SELECT id, business_name FROM business"
                + (scope.isUnrestricted() ? "" : " WHERE id IN (:ids)") + " ORDER BY id";
        return jdbc.query(sql, scope.isUnrestricted() ? Map.of() : Map.of("ids", ids),
                (rs, row) -> new WorkspaceOption(rs.getLong("id"), rs.getString("business_name")));
    }

    private List<WorkspaceOption> activeStoreOptions(UserScopeContext scope) {
        Long business = scope.getActiveBusinessId();
        List<Long> ids = scope.getWorkspaceStoreIds();
        if (business == null || (!scope.isUnrestricted() && (ids == null || ids.isEmpty()))) return List.of();
        // Include siblings of the selected store, but never assignments from another business.
        String sql = """
                SELECT s.id, s.store_name, s.country_code FROM store s
                JOIN business b ON b.id = s.business_id
                WHERE b.id = :business AND b.status = 1 AND s.status = 1
                """ + (scope.isUnrestricted() ? "" : " AND s.id IN (:ids)") + " ORDER BY s.id";
        boolean showNames = scope.hasPermission("store.read");
        return jdbc.query(sql, scope.isUnrestricted() ? Map.of("business", business)
                        : Map.of("business", business, "ids", ids),
                (rs, row) -> new WorkspaceOption(rs.getLong("id"), showNames ? rs.getString("store_name") : null,
                        StoreCurrency.code(rs.getString("country_code"))));
    }

    private List<Long> inactiveIds(String query, List<Long> ids, boolean unrestricted) {
        if (unrestricted) return jdbc.queryForList(query, Map.of(), Long.class);
        if (ids == null || ids.isEmpty()) return List.of();
        return jdbc.queryForList(query + " AND target.id IN (:ids)", Map.of("ids", ids), Long.class);
    }

    private String employeeStatus(UserScopeContext scope) {
        if (scope.isUnrestricted() || (scope.getAccessibleBusinessIds() != null
                && !scope.getAccessibleBusinessIds().isEmpty())) return null;
        return jdbc.queryForObject("""
                SELECT CASE WHEN COUNT(*) = 0 THEN NULL
                    WHEN SUM(status = 'SUSPENDED') > 0 THEN 'SUSPENDED'
                    ELSE 'INACTIVE' END FROM membership WHERE user_id = :id
                """, Map.of("id", scope.getUserId()), String.class);
    }


    @GetMapping("/context")
    @Operation(summary = "Get current user scope context for this request")
    public ResponseEntity<APIResponse<MeContextResponse>> getContext() {
        log.trace("[6-MeContextController] ENTER: /api/me/context");
        
        UserScopeContext scope = UserScopeContextHolder.require();
        log.trace("[6-MeContextController] SCOPE: userId={} email={} roles={} unrestricted={}", 
            scope.getUserId(), scope.getEmail(), scope.getRoles(), scope.isUnrestricted());
        
        var disabled = capabilities.disabledCapabilities(scope);
        MeContextResponse body = MeContextResponse.builder()
                .workspaceBusinesses(workspaceBusinesses(scope))
                .activeStoreOptions(activeStoreOptions(scope))
                .userId(scope.getUserId())
                .email(scope.getEmail())
                .roles(scope.getRoles())
                .permissions(scope.getPermissions())
                .accessibleStoreIds(scope.getAccessibleStoreIds())
                .accessibleBusinessIds(scope.getAccessibleBusinessIds())
                .activeStoreId(scope.getActiveStoreId())
                .activeBusinessId(scope.getActiveBusinessId())
                .unrestricted(scope.isUnrestricted())
                .inactiveBusinessIds(inactiveIds("SELECT target.id FROM business target WHERE target.status <> 1",
                        scope.getAccessibleBusinessIds(), scope.isUnrestricted()))
                .inactiveStoreIds(inactiveIds("""
                        SELECT target.id FROM store target LEFT JOIN business b ON b.id = target.business_id
                        WHERE (target.status <> 1 OR b.status <> 1 OR b.id IS NULL)
                        """, scope.getAccessibleStoreIds(), scope.isUnrestricted()))
                .disabledCapabilities(disabled.stream().map(Enum::name).toList())
                .disabledPaths(disabled.stream().flatMap(key -> key.paths.stream()).toList())
                .manageCapabilities(CapabilityEngine.canManage(scope))
                .employeeStatus(employeeStatus(scope))
                .build();
        
        log.trace("[6-MeContextController] RETURN: Success");
        return APIResponse.success(body, "Current user context");
    }
}
