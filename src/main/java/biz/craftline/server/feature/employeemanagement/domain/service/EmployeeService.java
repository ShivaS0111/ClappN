package biz.craftline.server.feature.employeemanagement.domain.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.MembershipRoleDelegation;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.employeemanagement.api.mapper.EmployeeMapper;
import biz.craftline.server.feature.employeemanagement.domain.model.Employee;
import biz.craftline.server.feature.membership.domain.service.MembershipHistoryService;
import biz.craftline.server.feature.membership.domain.service.MembershipStoreAssignmentPolicy;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileEntity;
import biz.craftline.server.feature.membership.infra.entity.EmployeeProfileHistoryEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipRoleAssignmentHistoryEntity;
import biz.craftline.server.feature.membership.infra.entity.MembershipStatusHistoryEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RoleRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Employee API facade over Membership (tenancy/roles/scopes) + EmployeeProfile (HR).
 * Response id = membership id.
 */
@Slf4j
@Service
public class EmployeeService {

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private MembershipRoleDelegation roleDelegation;

    @Autowired
    private BusinessActionAuthorization businessAuthorization;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private SecurityContextService securityContextService;

    @Autowired
    private MembershipHistoryService membershipHistoryService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountMailService accountMailService;

    @Transactional(readOnly = true)
    public List<Employee> getAllEmployees() {
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            return membershipRepository.findAll().stream()
                    .map(EmployeeMapper::fromMembership)
                    .collect(Collectors.toList());
        }
        if (accessibleStoreIds.isEmpty()) {
            List<Long> accessibleBusinessIds = securityContextService.getAccessibleBusinessIds();
            if (accessibleBusinessIds != null && !accessibleBusinessIds.isEmpty()) {
                return membershipRepository.findByBusinessIdIn(accessibleBusinessIds).stream()
                        .map(EmployeeMapper::fromMembership)
                        .collect(Collectors.toList());
            }
            return List.of();
        }

        Set<Long> seen = new HashSet<>();
        List<Employee> byStore = membershipRepository.findByStoreScopeIn(accessibleStoreIds).stream()
                .filter(m -> seen.add(m.getId()))
                .map(EmployeeMapper::fromMembership)
                .collect(Collectors.toList());

        List<Long> accessibleBusinessIds = securityContextService.getAccessibleBusinessIds();
        if (accessibleBusinessIds != null && !accessibleBusinessIds.isEmpty()) {
            membershipRepository.findByBusinessIdIn(accessibleBusinessIds).stream()
                    .filter(m -> m.getStoreScopes() == null || m.getStoreScopes().isEmpty())
                    .filter(m -> seen.add(m.getId()))
                    .map(EmployeeMapper::fromMembership)
                    .forEach(byStore::add);
        }
        return byStore;
    }

    @Transactional(readOnly = true)
    public Optional<Employee> getEmployeeById(Long id) {
        Optional<MembershipEntity> membership = membershipRepository.findById(id);
        membership.ifPresent(this::assertCanAccessMembership);
        return membership.map(EmployeeMapper::fromMembership);
    }

    @Transactional(readOnly = true)
    public List<Employee> getEmployeesByStoreId(Long storeId) {
        securityContextService.validateStoreAccess(storeId);
        return membershipRepository.findByStoreScopeIn(List.of(storeId)).stream()
                .map(EmployeeMapper::fromMembership)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<Employee> getEmployeesByBusinessId(Long businessId) {
        securityContextService.validateBusinessAccess(businessId);
        return membershipRepository.findByBusinessId(businessId).stream()
                .map(EmployeeMapper::fromMembership)
                .collect(Collectors.toList());
    }

    @Transactional
    public Employee createEmployee(Employee employee) {
        if (employee == null) {
            throw new IllegalArgumentException("Employee request is required");
        }
        if (employee.getUserId() == null) {
            throw new IllegalArgumentException("userId is required");
        }
        Long businessId = validateCreateScope(employee);
        employee.setBusinessId(businessId);
        RoleEntity role = resolveRole(employee.getRoleId());
        if (role != null) {
            roleDelegation.validate(businessId, role);
        }
        MembershipEntity membership = membershipRepository
                .findByUserIdAndBusinessId(employee.getUserId(), businessId)
                .orElseGet(() -> MembershipEntity.builder()
                        .userId(employee.getUserId())
                        .businessId(businessId)
                        .status(MembershipEntity.STATUS_ACTIVE)
                        .roles(new HashSet<>())
                        .storeScopes(new HashSet<>())
                        .build());
        if (employee.getStoreId() == null) checkRetainedStores(membership);
        validateRequiredStoreAssignment(membership, role, employee);

        // Brand-new membership: previous state is null so history reflects the initial grant
        // instead of a no-op ACTIVE->ACTIVE entry.
        boolean isNewMembership = membership.getId() == null;
        String previousStatus = isNewMembership ? null : membership.getStatus();
        Long previousBusinessId = membership.getBusinessId();
        Map<String, String> beforeProfile = MembershipHistoryService.withBusinessId(
                MembershipHistoryService.snapshotProfile(membership.getProfile()), previousBusinessId);

        if (employee.getStatus() != null && !employee.getStatus().isBlank()) {
            membership.setStatus(employee.getStatus());
        } else if (membership.getStatus() == null
                || MembershipEntity.STATUS_INACTIVE.equalsIgnoreCase(membership.getStatus())
                || MembershipEntity.STATUS_SUSPENDED.equalsIgnoreCase(membership.getStatus())) {
            // New hire or rehire via create: default to ACTIVE (do not leave prior INACTIVE stuck).
            membership.setStatus(MembershipEntity.STATUS_ACTIVE);
        }

        boolean rehiring = !isNewMembership
                && MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(membership.getStatus())
                && previousStatus != null
                && !MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(previousStatus);
        if (rehiring && membership.getProfile() != null
                && (employee.getLeaveDate() == null || employee.getLeaveDate().isBlank())) {
            membership.getProfile().setLeaveDate(null);
        }

        if (!isNewMembership && role == null
                && MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(membership.getStatus())
                && !MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(previousStatus)) {
            validateRetainedRoles(membership, businessId);
        }
        applyRole(membership, role);
        applyStoreScope(membership, employee.getStoreId());
        applyProfile(membership, employee);

        MembershipEntity saved = membershipRepository.save(membership);
        recordHistory(saved, previousStatus, beforeProfile, previousBusinessId);
        if (MembershipEntity.STATUS_INACTIVE.equalsIgnoreCase(saved.getStatus())
                || MembershipEntity.STATUS_SUSPENDED.equalsIgnoreCase(saved.getStatus())) {
            membershipHistoryService.closeOpenRoleAssignments(saved.getId());
        }
        return EmployeeMapper.fromMembership(saved);
    }

    /**
     * Grants the first owner membership for a newly created business.
     * Used by public self-serve signup, which has no signed-in caller.
     */
    @Transactional
    public void grantOwnerMembership(Long userId, Long businessId, String name, String email, String phone) {
        if (userId == null || businessId == null) {
            throw new IllegalArgumentException("Owner and business are required");
        }
        RoleEntity role = roleRepository.findByName("BUSINESS_OWNER")
                .orElseThrow(() -> new IllegalStateException("BUSINESS_OWNER role not found"));
        MembershipEntity membership = membershipRepository.findByUserIdAndBusinessId(userId, businessId)
                .orElseGet(() -> MembershipEntity.builder()
                        .userId(userId)
                        .businessId(businessId)
                        .status(MembershipEntity.STATUS_ACTIVE)
                        .roles(new HashSet<>())
                        .storeScopes(new HashSet<>())
                        .build());
        membership.setStatus(MembershipEntity.STATUS_ACTIVE);
        applyRole(membership, role);
        Employee owner = new Employee();
        owner.setUserId(userId);
        owner.setBusinessId(businessId);
        owner.setName(name);
        owner.setEmail(email);
        owner.setPhone(phone);
        owner.setEmployeeCode("OWNER-" + businessId);
        applyProfile(membership, owner);
        MembershipEntity saved = membershipRepository.save(membership);
        recordHistory(saved, null, MembershipHistoryService.withBusinessId(Map.of(), businessId), businessId);
    }

    private void validateCreateEmployeeRequest(Employee employee) {
    }

    @Transactional
    public Employee updateEmployee(Long id, Employee updates) {
        MembershipEntity membership = membershipRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Employee (membership) not found: " + id));
        assertCanAccessMembership(membership);

        String previousStatus = membership.getStatus();
        Long previousBusinessId = membership.getBusinessId();
        businessAuthorization.require(previousBusinessId, "user.update");
        securityContextService.requireOperationalBusiness(previousBusinessId);
        Map<String, String> beforeProfile = MembershipHistoryService.withBusinessId(
                MembershipHistoryService.snapshotProfile(membership.getProfile()), previousBusinessId);

        Long destinationBusinessId = updates.getBusinessId() != null ? updates.getBusinessId() : previousBusinessId;
        boolean businessChanged = !Objects.equals(destinationBusinessId, previousBusinessId);
        if (businessChanged) {
            securityContextService.validateBusinessAccess(destinationBusinessId);
            businessAuthorization.require(destinationBusinessId, "user.update");
            securityContextService.requireOperationalBusiness(destinationBusinessId);
        }
        List<Long> storeIds = updates.getStoreIds();
        if (storeIds != null) {
            validateStoreAssignmentUpdate(membership, destinationBusinessId, updates);
        } else if (updates.getStoreId() != null) {
            securityContextService.validateStoreAccess(updates.getStoreId());
            validateStoreOwnership(updates.getStoreId(), destinationBusinessId);
        } else if (businessChanged && membership.getStoreScopes() != null) {
            for (Long assignedStoreId : membership.getStoreScopes()) {
                securityContextService.validateStoreAccess(assignedStoreId);
                validateStoreOwnership(assignedStoreId, destinationBusinessId);
            }
        }
        RoleEntity role = resolveRole(updates.getRoleId());
        if (role != null) {
            roleDelegation.validate(destinationBusinessId, role);
        } else if (businessChanged || (MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(updates.getStatus())
                && !MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(previousStatus))) {
            validateRetainedRoles(membership, destinationBusinessId);
        }
        if (storeIds == null && updates.getStoreId() == null) checkRetainedStores(membership);
        validateRequiredStoreAssignment(membership, role, updates);
        if (businessChanged) {
            membership.getAllowedPermissions().clear();
            membership.getDeniedPermissions().clear();
            membership.setBusinessId(destinationBusinessId);
        }
        if (updates.getStatus() != null && !updates.getStatus().isBlank()) {
            membership.setStatus(updates.getStatus());
        }
        applyRole(membership, role);
        if (storeIds != null) {
            membership.setStoreScopes(new HashSet<>(storeIds));
        } else if (updates.getStoreId() != null) {
            applyStoreScope(membership, updates.getStoreId());
        }
        applyProfile(membership, updates);

        MembershipEntity saved = membershipRepository.save(membership);
        recordHistory(saved, previousStatus, beforeProfile, previousBusinessId);

        // Exit via update: close role-assignment periods in history (roles retained on membership).
        if ((MembershipEntity.STATUS_INACTIVE.equalsIgnoreCase(saved.getStatus())
                || MembershipEntity.STATUS_SUSPENDED.equalsIgnoreCase(saved.getStatus()))
                && previousStatus != null
                && !previousStatus.equalsIgnoreCase(saved.getStatus())) {
            membershipHistoryService.closeOpenRoleAssignments(saved.getId());
        }
        return EmployeeMapper.fromMembership(saved);
    }

    @Transactional(readOnly = true)
    public StoreAssignment getStoreAssignment(Long id) {
        MembershipEntity membership = membershipRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Employee (membership) not found: " + id));
        assertCanAccessMembership(membership);
        Long businessId = membership.getBusinessId();
        businessAuthorization.require(businessId, "user.update");
        businessAuthorization.require(businessId, "store.read");
        UserScopeContext actor = UserScopeContextHolder.require();
        Set<Long> scopes = membership.getStoreScopes();
        boolean businessWide = scopes == null || scopes.isEmpty();
        List<Long> assigned = businessWide ? List.of() : scopes.stream()
                .filter(actor::canAccessStore).sorted().toList();
        List<StoreOption> stores = storeRepository.findByBusinessId(businessId).stream()
                .filter(store -> actor.canAccessStore(store.getId()))
                .map(store -> new StoreOption(store.getId(), store.getStoreName()))
                .toList();
        return new StoreAssignment(assigned, businessWide, canReplaceStoreAssignment(membership, actor),
                actor.canAccessBusinessWideStores(businessId),
                MembershipStoreAssignmentPolicy.requiresSelectedStores(membership.getRoles()), stores);
    }

    private void validateRequiredStoreAssignment(MembershipEntity membership, RoleEntity replacementRole, Employee request) {
        Set<RoleEntity> roles = replacementRole == null ? membership.getRoles() : Set.of(replacementRole);
        if (request.getStoreId() == null) {
            MembershipStoreAssignmentPolicy.validate(roles,
                    request.getStoreIds() == null ? membership.getStoreScopes() : request.getStoreIds());
        }
    }

    private boolean canReplaceStoreAssignment(MembershipEntity membership, UserScopeContext actor) {
        Set<Long> scopes = membership.getStoreScopes();
        return scopes == null || scopes.isEmpty()
                ? actor.canAccessBusinessWideStores(membership.getBusinessId())
                : scopes.stream().allMatch(actor::canAccessStore);
    }

    private void validateStoreAssignmentUpdate(MembershipEntity membership, Long destinationBusinessId, Employee updates) {
        if (updates.getStoreId() != null) {
            throw new IllegalArgumentException("Supply either storeIds or storeId");
        }
        UserScopeContext actor = UserScopeContextHolder.require();
        if (!canReplaceStoreAssignment(membership, actor)) {
            throw new AccessDeniedException("You do not have access to manage all current store assignments");
        }
        if (updates.getStoreIds().isEmpty() && !actor.canAccessBusinessWideStores(destinationBusinessId)) {
            throw new AccessDeniedException("Business-wide store access is required to assign business-wide scope");
        }
        for (Long storeId : updates.getStoreIds()) {
            if (storeId == null) {
                throw new IllegalArgumentException("Store assignment IDs cannot be null");
            }
            securityContextService.validateStoreAccess(storeId);
            validateStoreOwnership(storeId, destinationBusinessId);
        }
    }

    public record StoreAssignment(List<Long> storeIds, boolean businessWide, boolean canEdit,
                                  boolean canAssignBusinessWide, boolean requiresSelectedStores, List<StoreOption> stores) {}

    public record StoreOption(Long id, String name) {}

    @Transactional
    public void deleteEmployee(Long id) {
        deleteEmployee(id, null);
    }

    @Transactional
    public Employee deleteEmployee(Long id, String reason) {
        return deactivateEmployee(id, reason, "user.delete");
    }

    @Transactional
    public Employee deactivateEmployee(Long id) {
        return deactivateEmployee(id, null);
    }

    @Transactional
    public Employee deactivateEmployee(Long id, String reason) {
        return deactivateEmployee(id, reason, "user.update");
    }

    private Employee deactivateEmployee(Long id, String reason, String permission) {
        MembershipEntity membership = membershipRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Employee (membership) not found: " + id));
        assertCanAccessMembership(membership);
        businessAuthorization.require(membership.getBusinessId(), permission);
        securityContextService.requireOperationalBusiness(membership.getBusinessId());
        String previousStatus = membership.getStatus();
        Long previousBusinessId = membership.getBusinessId();
        Map<String, String> beforeProfile = MembershipHistoryService.withBusinessId(
                MembershipHistoryService.snapshotProfile(membership.getProfile()), previousBusinessId);

        membership.setStatus(MembershipEntity.STATUS_INACTIVE);
        if (membership.getProfile() == null) {
            membership.setProfile(EmployeeProfileEntity.builder()
                    .userId(membership.getUserId())
                    .membership(membership)
                    .build());
        }
        if (membership.getProfile().getLeaveDate() == null
                || membership.getProfile().getLeaveDate().isBlank()) {
            membership.getProfile().setLeaveDate(LocalDate.now().toString());
        }

        MembershipEntity saved = membershipRepository.save(membership);
        membershipHistoryService.recordStatusChange(
                saved.getId(), previousStatus, saved.getStatus(), reason);
        membershipHistoryService.closeOpenRoleAssignments(saved.getId());
        membershipHistoryService.recordProfileFieldChanges(
                saved.getId(),
                beforeProfile,
                MembershipHistoryService.withBusinessId(
                        MembershipHistoryService.snapshotProfile(saved.getProfile()),
                        saved.getBusinessId()));
        if (!MembershipEntity.STATUS_INACTIVE.equalsIgnoreCase(previousStatus)) {
            notifyMembershipStatus(saved, false);
        }
        return EmployeeMapper.fromMembership(saved);
    }

    @Transactional
    public Employee activateEmployee(Long id) {
        return activateEmployee(id, null);
    }

    @Transactional
    public Employee activateEmployee(Long id, String reason) {
        MembershipEntity membership = membershipRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Employee (membership) not found: " + id));
        assertCanAccessMembership(membership);
        businessAuthorization.require(membership.getBusinessId(), "user.update");
        securityContextService.requireOperationalBusiness(membership.getBusinessId());
        checkRetainedStores(membership);
        String previousStatus = membership.getStatus();
        Long previousBusinessId = membership.getBusinessId();
        Map<String, String> beforeProfile = MembershipHistoryService.withBusinessId(
                MembershipHistoryService.snapshotProfile(membership.getProfile()), previousBusinessId);

        if (!MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(previousStatus)) {
            validateRetainedRoles(membership, previousBusinessId);
        }
        membership.setStatus(MembershipEntity.STATUS_ACTIVE);
        if (membership.getProfile() != null) {
            membership.getProfile().setLeaveDate(null);
        }

        MembershipEntity saved = membershipRepository.save(membership);
        membershipHistoryService.recordStatusChange(
                saved.getId(), previousStatus, saved.getStatus(), reason);
        membershipHistoryService.recordRoleAssignmentChanges(
                saved.getId(), saved.getUserId(), saved.getBusinessId(),
                saved.getRoles(), saved.getStoreScopes());
        membershipHistoryService.recordProfileFieldChanges(
                saved.getId(),
                beforeProfile,
                MembershipHistoryService.withBusinessId(
                        MembershipHistoryService.snapshotProfile(saved.getProfile()),
                        saved.getBusinessId()));
        if (!MembershipEntity.STATUS_ACTIVE.equalsIgnoreCase(previousStatus)) {
            notifyMembershipStatus(saved, true);
        }
        return EmployeeMapper.fromMembership(saved);
    }

    private void notifyMembershipStatus(MembershipEntity membership, boolean active) {
        if (membership.getUserId() == null) {
            return;
        }
        userRepository.findById(membership.getUserId()).ifPresent(user -> {
            String email = user.getEmail();
            String name = user.getFullName();
            accountMailService.afterCommit(() -> accountMailService.sendMembershipStatus(email, name, active));
        });
    }

    /**
     * Full change history for an employee's membership: status, roles, profile fields,
     * and derived employment periods.
     */
    @Transactional(readOnly = true)
    public EmployeeHistory getEmployeeHistory(Long id) {
        MembershipEntity membership = membershipRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Employee (membership) not found: " + id));
        assertCanAccessMembership(membership);
        List<MembershipStatusHistoryEntity> statusHistory =
                membershipHistoryService.getStatusHistory(id);
        return new EmployeeHistory(
                id,
                statusHistory,
                membershipHistoryService.getRoleAssignmentHistory(id),
                membershipHistoryService.getProfileHistory(id),
                MembershipHistoryService.deriveEmploymentPeriods(statusHistory));
    }

    private void recordHistory(MembershipEntity saved, String previousStatus,
                               Map<String, String> beforeProfile, Long previousBusinessId) {
        membershipHistoryService.recordStatusChange(saved.getId(), previousStatus, saved.getStatus());
        membershipHistoryService.recordRoleAssignmentChanges(
                saved.getId(), saved.getUserId(), saved.getBusinessId(),
                saved.getRoles(), saved.getStoreScopes());
        membershipHistoryService.recordProfileFieldChanges(
                saved.getId(),
                beforeProfile != null
                        ? beforeProfile
                        : MembershipHistoryService.withBusinessId(Map.of(), previousBusinessId),
                MembershipHistoryService.withBusinessId(
                        MembershipHistoryService.snapshotProfile(saved.getProfile()),
                        saved.getBusinessId()));
    }

    /** Aggregate holder for employee/membership change history. */
    public record EmployeeHistory(
            Long membershipId,
            List<MembershipStatusHistoryEntity> statusHistory,
            List<MembershipRoleAssignmentHistoryEntity> roleAssignmentHistory,
            List<EmployeeProfileHistoryEntity> profileHistory,
            List<MembershipHistoryService.EmploymentPeriod> employmentPeriods) {
    }

    private void assertCanAccessMembership(MembershipEntity m) {
        if (m.getBusinessId() != null) {
            List<Long> businessIds = securityContextService.getAccessibleBusinessIds();
            if (businessIds == null || businessIds.contains(m.getBusinessId())) {
                return;
            }
        }
        List<Long> storeIds = securityContextService.getAccessibleStoreIds();
        if (storeIds == null) {
            return;
        }
        if (m.getStoreScopes() != null && m.getStoreScopes().stream().anyMatch(storeIds::contains)) {
            return;
        }
        throw new AccessDeniedException("You do not have access to membership: " + m.getId());
    }

    @Transactional(readOnly = true)
    public void authorizeProvisioning(Employee employee) {
        Long businessId = validateCreateScope(employee);
        RoleEntity role = resolveRole(employee.getRoleId());
        if (role != null) {
            roleDelegation.validate(businessId, role);
        }
    }

    private Long validateCreateScope(Employee employee) {
        Long businessId = resolveBusinessId(employee);
        if (businessId == null) {
            throw new IllegalArgumentException("businessId or storeId is required");
        }
        securityContextService.validateBusinessAccess(businessId);
        businessAuthorization.require(businessId, "user.create");
        securityContextService.requireOperationalBusiness(businessId);
        if (employee.getStoreId() != null) {
            securityContextService.validateStoreAccess(employee.getStoreId());
            validateStoreOwnership(employee.getStoreId(), businessId);
        }
        return businessId;
    }

    private void validateRetainedRoles(MembershipEntity membership, Long businessId) {
        if (membership.getRoles() != null) {
            membership.getRoles().forEach(role -> roleDelegation.validate(businessId, role));
        }
    }

    private Long resolveBusinessId(Employee employee) {
        if (employee.getBusinessId() != null) {
            return employee.getBusinessId();
        }
        if (employee.getStoreId() == null) {
            return null;
        }
        return storeRepository.findById(employee.getStoreId())
                .map(StoreEntity::getBusiness)
                .map(b -> b != null ? b.getId() : null)
                .orElse(null);
    }

    private void checkRetainedStores(MembershipEntity membership) {
        if (membership.getStoreScopes() != null) {
            membership.getStoreScopes().forEach(securityContextService::requireOperationalStore);
        }
    }

    private void validateStoreOwnership(Long storeId, Long businessId) {
        securityContextService.requireOperationalStore(storeId);
        if (businessId == null || !storeRepository.existsByIdAndBusiness_Id(storeId, businessId)) {
            throw new IllegalArgumentException("Assigned stores must belong to the employee business");
        }
    }

    private RoleEntity resolveRole(Long roleId) {
        return roleId == null ? null : roleRepository.findById(roleId)
                .orElseThrow(() -> new IllegalArgumentException("Role not found: " + roleId));
    }

    private void applyRole(MembershipEntity membership, RoleEntity role) {
        if (role == null) {
            return;
        }
        if (membership.getRoles() == null) {
            membership.setRoles(new HashSet<>());
        }
        // Single primary role for API compatibility (replace set)
        membership.getRoles().clear();
        membership.getRoles().add(role);
    }

    private void applyStoreScope(MembershipEntity membership, Long storeId) {
        if (storeId == null) {
            return;
        }
        // Replace (not accumulate) primary store scope for API compatibility
        Set<Long> scopes = new HashSet<>();
        scopes.add(storeId);
        membership.setStoreScopes(scopes);
    }

    private void applyProfile(MembershipEntity membership, Employee employee) {
        EmployeeProfileEntity profile = membership.getProfile();
        if (profile == null) {
            profile = EmployeeProfileEntity.builder()
                    .userId(employee.getUserId() != null ? employee.getUserId() : membership.getUserId())
                    .membership(membership)
                    .build();
            membership.setProfile(profile);
        }
        if (employee.getUserId() != null) {
            profile.setUserId(employee.getUserId());
        } else if (profile.getUserId() == null) {
            profile.setUserId(membership.getUserId());
        }
        if (employee.getEmployeeCode() != null) {
            profile.setEmployeeNumber(employee.getEmployeeCode());
        }
        if (employee.getJoinDate() != null) {
            profile.setHireDate(employee.getJoinDate());
        }
        if (employee.getJobTitle() != null) {
            profile.setJobTitle(employee.getJobTitle());
        }
        if (employee.getName() != null) {
            profile.setName(employee.getName());
        }
        if (employee.getFirstName() != null) {
            profile.setFirstName(employee.getFirstName());
        }
        if (employee.getLastName() != null) {
            profile.setLastName(employee.getLastName());
        }
        if (employee.getSurName() != null) {
            profile.setSurName(employee.getSurName());
        }
        if (employee.getEmail() != null) {
            profile.setEmail(employee.getEmail());
        }
        if (employee.getPhone() != null) {
            profile.setPhone(employee.getPhone());
        }
        if (employee.getLeaveDate() != null) {
            profile.setLeaveDate(employee.getLeaveDate());
        }
    }
}
