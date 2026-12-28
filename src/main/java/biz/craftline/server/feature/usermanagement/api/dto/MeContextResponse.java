package biz.craftline.server.feature.usermanagement.api.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * Current request identity + scope for the frontend (and debugging).
 */
@Data
@Builder
public class MeContextResponse {
    public record WorkspaceOption(Long id, String name, String currencyCode) {
        public WorkspaceOption(Long id, String name) { this(id, name, null); }
    }
    private List<WorkspaceOption> workspaceBusinesses;
    private List<WorkspaceOption> activeStoreOptions;
    private Long userId;
    private String email;
    private List<String> roles;
    private Set<String> permissions;
    private List<Long> accessibleStoreIds;
    private List<Long> accessibleBusinessIds;
    private Long activeStoreId;
    private Long activeBusinessId;
    private boolean unrestricted;
    private List<Long> inactiveBusinessIds;
    private List<Long> inactiveStoreIds;
    private String employeeStatus;
    private List<String> disabledCapabilities;
    private List<String> disabledPaths;
    private boolean manageCapabilities;
}
