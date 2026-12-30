package biz.craftline.server.feature.employeemanagement.domain.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.MembershipRoleDelegation;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.employeemanagement.domain.model.Employee;
import biz.craftline.server.feature.membership.domain.service.MembershipHistoryService;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RoleRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock private MembershipRepository membershipRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private MembershipRoleDelegation roleDelegation;
    @Mock private BusinessActionAuthorization businessAuthorization;
    @Mock private StoreRepository storeRepository;
    @Mock private SecurityContextService securityContextService;
    @Mock private MembershipHistoryService membershipHistoryService;
    @Mock private UserRepository userRepository;
    @Mock private AccountMailService accountMailService;

    @InjectMocks
    private EmployeeService employeeService;

    @BeforeEach
    void setUp() {
        lenient().when(securityContextService.getAccessibleStoreIds()).thenReturn(null);
        lenient().doNothing().when(securityContextService).validateStoreAccess(anyLong());
        lenient().doNothing().when(securityContextService).validateBusinessAccess(anyLong());
        lenient().when(userRepository.findById(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void clearWorkspace() {
        UserScopeContextHolder.clear();
    }

    @Test
    void updateEmployee_replacesMultipleStoresAndRestoresBusinessWideWithoutChangingRoles() {
        UserScopeContextHolder.set(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(3L))
                .businessWideStoreBusinessIds(Set.of(3L)).accessibleStoreIds(List.of(11L, 12L)).build());
        MembershipEntity existing = membership(1L, 2L, 3L);
        RoleEntity role = new RoleEntity();
        role.setId(8L);
        existing.getRoles().add(role);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(storeRepository.existsByIdAndBusiness_Id(11L, 3L)).thenReturn(true);
        when(storeRepository.existsByIdAndBusiness_Id(12L, 3L)).thenReturn(true);

        Employee updates = new Employee();
        updates.setStoreIds(List.of(12L, 11L));
        Employee scoped = employeeService.updateEmployee(1L, updates);
        assertEquals(List.of(11L, 12L), scoped.getStoreIds());
        assertEquals(List.of(8L), scoped.getRoleIds());

        updates.setStoreIds(List.of());
        Employee wide = employeeService.updateEmployee(1L, updates);
        assertTrue(wide.getStoreIds().isEmpty());
        assertEquals(List.of(8L), wide.getRoleIds());
    }

    @Test
    void updateEmployee_storeScopedEditorCannotRemoveHiddenAssignmentsOrGrantBusinessWide() {
        UserScopeContextHolder.set(UserScopeContext.builder().accessibleStoreIds(List.of(11L)).build());
        MembershipEntity existing = membership(1L, 2L, 3L);
        existing.getStoreScopes().addAll(Set.of(11L, 12L));
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(existing));
        Employee updates = new Employee();
        updates.setStoreIds(List.of(11L));
        assertThrows(AccessDeniedException.class, () -> employeeService.updateEmployee(1L, updates));
        assertEquals(Set.of(11L, 12L), existing.getStoreScopes());

        existing.getStoreScopes().remove(12L);
        updates.setStoreIds(List.of());
        assertThrows(AccessDeniedException.class, () -> employeeService.updateEmployee(1L, updates));
        assertEquals(Set.of(11L), existing.getStoreScopes());
        verify(membershipRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"STORE_MANAGER", "STORE_ADMIN", "CASHIER"})
    void updateEmployee_rejectsEmptyStoreAssignmentForStoreBasedRoles(String roleName) {
        UserScopeContextHolder.set(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(3L))
                .businessWideStoreBusinessIds(Set.of(3L)).accessibleStoreIds(List.of(11L)).build());
        MembershipEntity existing = membership(1L, 2L, 3L);
        RoleEntity role = new RoleEntity();
        role.setName(roleName);
        existing.getRoles().add(role);
        existing.getStoreScopes().add(11L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(existing));
        Employee updates = new Employee();
        updates.setStoreIds(List.of());
        assertThrows(IllegalArgumentException.class, () -> employeeService.updateEmployee(1L, updates));
        assertEquals(Set.of(11L), existing.getStoreScopes());
        verify(membershipRepository, never()).save(any());
    }

    private MembershipEntity membership(Long id, Long userId, Long businessId) {
        return MembershipEntity.builder()
                .id(id)
                .userId(userId)
                .businessId(businessId)
                .status(MembershipEntity.STATUS_ACTIVE)
                .roles(new HashSet<>())
                .storeScopes(new HashSet<>())
                .build();
    }

    @Test
    void getAllEmployees_unrestricted_returnsAll() {
        when(membershipRepository.findAll()).thenReturn(List.of(membership(1L, 10L, 2L)));
        List<Employee> result = employeeService.getAllEmployees();
        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
    }

    @Test
    void getAllEmployees_byStoreScope() {
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(5L));
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of());
        when(membershipRepository.findByStoreScopeIn(List.of(5L)))
                .thenReturn(List.of(membership(1L, 10L, 2L)));

        List<Employee> result = employeeService.getAllEmployees();
        assertEquals(1, result.size());
    }

    @Test
    void getAllEmployees_emptyStores_fallsBackToBusiness() {
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of());
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(3L));
        when(membershipRepository.findByBusinessIdIn(List.of(3L)))
                .thenReturn(List.of(membership(2L, 11L, 3L)));

        assertEquals(1, employeeService.getAllEmployees().size());
    }

    @Test
    void getEmployeeById_present() {
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(membership(1L, 10L, 2L)));
        Optional<Employee> result = employeeService.getEmployeeById(1L);
        assertTrue(result.isPresent());
        assertEquals(10L, result.get().getUserId());
    }

    @Test
    void getEmployeesByStoreId_validatesStore() {
        when(membershipRepository.findByStoreScopeIn(List.of(5L))).thenReturn(List.of());
        employeeService.getEmployeesByStoreId(5L);
        verify(securityContextService).validateStoreAccess(5L);
    }

    @Test
    void getEmployeesByBusinessId_validatesBusiness() {
        when(membershipRepository.findByBusinessId(2L)).thenReturn(List.of());
        employeeService.getEmployeesByBusinessId(2L);
        verify(securityContextService).validateBusinessAccess(2L);
    }

    @Test
    void createEmployee_requiresUserId() {
        Employee e = new Employee();
        e.setBusinessId(1L);
        assertThrows(IllegalArgumentException.class, () -> employeeService.createEmployee(e));
    }

    @Test
    void createEmployee_requiresBusinessOrStore() {
        Employee e = new Employee();
        e.setUserId(9L);
        assertThrows(IllegalArgumentException.class, () -> employeeService.createEmployee(e));
    }

    @Test
    void createEmployee_newMembership_saves() {
        Employee e = new Employee();
        e.setUserId(9L);
        e.setBusinessId(2L);
        e.setName("Ada");
        e.setJobTitle("Cashier");

        when(membershipRepository.findByUserIdAndBusinessId(9L, 2L)).thenReturn(Optional.empty());
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> {
            MembershipEntity m = inv.getArgument(0);
            m.setId(100L);
            return m;
        });

        Employee created = employeeService.createEmployee(e);
        assertEquals(100L, created.getId());
        assertEquals("Ada", created.getName());
        verify(securityContextService).validateBusinessAccess(2L);
    }

    @Test
    void createEmployee_withRoleAndStore() {
        when(storeRepository.existsByIdAndBusiness_Id(5L, 2L)).thenReturn(true);
        Employee e = new Employee();
        e.setUserId(9L);
        e.setBusinessId(2L);
        e.setRoleId(4L);
        e.setStoreId(5L);

        RoleEntity role = new RoleEntity();
        role.setId(4L);
        when(roleRepository.findById(4L)).thenReturn(Optional.of(role));
        when(membershipRepository.findByUserIdAndBusinessId(9L, 2L)).thenReturn(Optional.empty());
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> {
            MembershipEntity m = inv.getArgument(0);
            m.setId(101L);
            return m;
        });

        Employee created = employeeService.createEmployee(e);
        assertEquals(4L, created.getRoleId());
        assertEquals(5L, created.getStoreId());
        verify(securityContextService).validateStoreAccess(5L);
    }

    @Test
    void updateEmployee_notFound() {
        when(membershipRepository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class,
                () -> employeeService.updateEmployee(1L, new Employee()));
    }

    @Test
    void updateEmployee_updatesStatusAndProfile() {
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee updates = new Employee();
        updates.setStatus("INACTIVE");
        updates.setEmail("a@b.com");
        Employee result = employeeService.updateEmployee(1L, updates);
        assertEquals("INACTIVE", result.getStatus());
        assertEquals("a@b.com", result.getEmail());
    }

    @Test
    void deleteEmployee_success() {
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        employeeService.deleteEmployee(1L);
        verify(membershipRepository).save(m);
        assertEquals(MembershipEntity.STATUS_INACTIVE, m.getStatus());
        verify(membershipRepository, never()).delete(any());
        verify(membershipHistoryService).closeOpenRoleAssignments(1L);
        assertNotNull(m.getProfile().getLeaveDate());
    }

    @Test
    void deactivateEmployee_recordsReasonAndLeaveDate() {
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee result = employeeService.deactivateEmployee(1L, "contract ended");
        assertEquals(MembershipEntity.STATUS_INACTIVE, result.getStatus());
        assertNotNull(result.getLeaveDate());
        verify(membershipHistoryService).recordStatusChange(1L, MembershipEntity.STATUS_ACTIVE,
                MembershipEntity.STATUS_INACTIVE, "contract ended");
        verify(membershipHistoryService).closeOpenRoleAssignments(1L);
    }

    @Test
    void activateEmployee_clearsLeaveDateAndReopensRoles() {
        MembershipEntity m = membership(1L, 9L, 2L);
        m.setStatus(MembershipEntity.STATUS_INACTIVE);
        m.setProfile(biz.craftline.server.feature.membership.infra.entity.EmployeeProfileEntity.builder()
                .userId(9L)
                .membership(m)
                .leaveDate("2026-01-01")
                .build());
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee result = employeeService.activateEmployee(1L, "rehire");
        assertEquals(MembershipEntity.STATUS_ACTIVE, result.getStatus());
        assertNull(result.getLeaveDate());
        verify(membershipHistoryService).recordStatusChange(1L, MembershipEntity.STATUS_INACTIVE,
                MembershipEntity.STATUS_ACTIVE, "rehire");
        verify(membershipHistoryService).recordRoleAssignmentChanges(eq(1L), eq(9L), eq(2L), any(), any());
    }

    @Test
    void createEmployee_existingInactive_reactivatesByDefault() {
        Employee e = new Employee();
        e.setUserId(9L);
        e.setBusinessId(2L);
        e.setJobTitle("Cashier");
        MembershipEntity existing = membership(50L, 9L, 2L);
        existing.setStatus(MembershipEntity.STATUS_INACTIVE);
        when(membershipRepository.findByUserIdAndBusinessId(9L, 2L)).thenReturn(Optional.of(existing));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee result = employeeService.createEmployee(e);
        assertEquals(MembershipEntity.STATUS_ACTIVE, result.getStatus());
        assertEquals(50L, result.getId());
    }

    @Test
    void getEmployeeHistory_includesProfileAndPeriods() {
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipHistoryService.getStatusHistory(1L)).thenReturn(List.of(
                biz.craftline.server.feature.membership.infra.entity.MembershipStatusHistoryEntity.builder()
                        .newStatus("ACTIVE")
                        .changedAt(java.sql.Timestamp.valueOf("2026-01-01 00:00:00"))
                        .build()));
        when(membershipHistoryService.getRoleAssignmentHistory(1L)).thenReturn(List.of());
        when(membershipHistoryService.getProfileHistory(1L)).thenReturn(List.of());

        EmployeeService.EmployeeHistory history = employeeService.getEmployeeHistory(1L);
        assertEquals(1L, history.membershipId());
        assertEquals(1, history.employmentPeriods().size());
        assertNull(history.employmentPeriods().get(0).endedAt());
    }

    @Test
    void assertCanAccessMembership_deniedForNonAdmin() {
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(99L));
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(88L));
        MembershipEntity m = membership(1L, 9L, 2L);
        m.setStoreScopes(Set.of(1L));
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));

        assertThrows(AccessDeniedException.class, () -> employeeService.getEmployeeById(1L));
    }

    @Test
    void createEmployee_nullRequest_throws() {
        assertThrows(IllegalArgumentException.class, () -> employeeService.createEmployee(null));
    }

    @Test
    void getAllEmployees_emptyStoresAndBusiness_returnsEmpty() {
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of());
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of());
        assertTrue(employeeService.getAllEmployees().isEmpty());
    }

    @Test
    void getAllEmployees_mergesBusinessLevelMemberships() {
        when(securityContextService.getAccessibleStoreIds()).thenReturn(List.of(5L));
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(3L));
        MembershipEntity storeMember = membership(1L, 10L, 2L);
        storeMember.setStoreScopes(Set.of(5L));
        MembershipEntity businessMember = membership(2L, 11L, 3L);
        businessMember.setStoreScopes(Set.of());
        when(membershipRepository.findByStoreScopeIn(List.of(5L))).thenReturn(List.of(storeMember));
        when(membershipRepository.findByBusinessIdIn(List.of(3L))).thenReturn(List.of(businessMember));

        List<Employee> result = employeeService.getAllEmployees();
        assertEquals(2, result.size());
    }

    @Test
    void createEmployee_resolvesBusinessFromStore() {
        when(storeRepository.existsByIdAndBusiness_Id(7L, 4L)).thenReturn(true);
        Employee e = new Employee();
        e.setUserId(9L);
        e.setStoreId(7L);
        StoreEntity store = new StoreEntity();
        BusinessEntity business = new BusinessEntity();
        business.setId(4L);
        store.setBusiness(business);
        when(storeRepository.findById(7L)).thenReturn(Optional.of(store));
        when(membershipRepository.findByUserIdAndBusinessId(9L, 4L)).thenReturn(Optional.empty());
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> {
            MembershipEntity m = inv.getArgument(0);
            m.setId(200L);
            return m;
        });

        Employee created = employeeService.createEmployee(e);
        assertEquals(200L, created.getId());
        verify(securityContextService).validateBusinessAccess(4L);
        verify(securityContextService).validateStoreAccess(7L);
    }

    @Test
    void createEmployee_existingMembership_updates() {
        Employee e = new Employee();
        e.setUserId(9L);
        e.setBusinessId(2L);
        e.setStatus("INACTIVE");
        MembershipEntity existing = membership(50L, 9L, 2L);
        when(membershipRepository.findByUserIdAndBusinessId(9L, 2L)).thenReturn(Optional.of(existing));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee result = employeeService.createEmployee(e);
        assertEquals("INACTIVE", result.getStatus());
        assertEquals(50L, result.getId());
        verify(membershipHistoryService).closeOpenRoleAssignments(50L);
    }

    @Test
    void createEmployee_invalidRole_throws() {
        Employee e = new Employee();
        e.setUserId(9L);
        e.setBusinessId(2L);
        e.setRoleId(99L);
        when(roleRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> employeeService.createEmployee(e));
        verifyNoInteractions(membershipRepository);
    }

    @Test
    void updateEmployee_changesBusinessId() {
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));
        when(membershipRepository.save(any(MembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        Employee updates = new Employee();
        updates.setBusinessId(5L);
        employeeService.updateEmployee(1L, updates);
        assertEquals(5L, m.getBusinessId());
        verify(securityContextService).validateBusinessAccess(5L);
        verify(businessAuthorization).require(2L, "user.update");
        verify(businessAuthorization).require(5L, "user.update");
    }

    @ParameterizedTest
    @ValueSource(longs = {2L, 5L})
    void transferRequiresUpdatePermissionInBothBusinesses(long deniedBusiness) {
        MembershipEntity existing = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(existing));
        doAnswer(invocation -> {
            if (invocation.getArgument(0, Long.class) == deniedBusiness) {
                throw new AccessDeniedException("Denied");
            }
            return null;
        }).when(businessAuthorization).require(anyLong(), eq("user.update"));
        Employee updates = new Employee();
        updates.setBusinessId(5L);

        assertThrows(AccessDeniedException.class, () -> employeeService.updateEmployee(1L, updates));
        assertEquals(2L, existing.getBusinessId());
        verify(membershipRepository, never()).save(any());
        verifyNoInteractions(membershipHistoryService);
    }

    @Test
    void createWithExistingUserRequiresTargetCreatePermission() {
        Employee employee = new Employee();
        employee.setUserId(9L);
        employee.setBusinessId(2L);
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).require(2L, "user.create");

        assertThrows(AccessDeniedException.class, () -> employeeService.createEmployee(employee));
        verifyNoInteractions(membershipRepository);
    }

    @Test
    void softDeleteRequiresTargetDeletePermission() {
        MembershipEntity existing = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(existing));
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).require(2L, "user.delete");

        assertThrows(AccessDeniedException.class, () -> employeeService.deleteEmployee(1L, "archive"));
        assertEquals(MembershipEntity.STATUS_ACTIVE, existing.getStatus());
        verify(membershipRepository, never()).save(any());
    }

    @Test
    void updateEmployee_doesNotTransferAnExistingStoreToAnotherBusiness() {
        MembershipEntity membership = membership(1L, 9L, 2L);
        membership.getStoreScopes().add(7L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(membership));
        Employee updates = new Employee();
        updates.setBusinessId(5L);

        assertThrows(IllegalArgumentException.class, () -> employeeService.updateEmployee(1L, updates));
        assertEquals(2L, membership.getBusinessId());
        verify(membershipRepository, never()).save(any());
    }

    @Test
    void assertCanAccessMembership_allowedViaBusiness() {
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(2L));
        MembershipEntity m = membership(1L, 9L, 2L);
        when(membershipRepository.findById(1L)).thenReturn(Optional.of(m));

        assertTrue(employeeService.getEmployeeById(1L).isPresent());
    }
}
