package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.BusinessEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.employeemanagement.domain.service.EmployeeService;
import biz.craftline.server.feature.usermanagement.domain.model.Role;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.RoleService;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BusinessEntityServiceImplTest {
    @Mock
    private BusinessEntityJpaRepository businessEntityRepository;
    @Mock
    private BusinessEntityMapper mapper;
    @Mock
    private SecurityContextService securityContextService;
    @Mock private BusinessActionAuthorization businessAuthorization;
    @Mock private EmployeeService employeeService;
    @Mock private RoleService roleService;
    @Mock private UserService userService;
    @Mock private biz.craftline.server.config.mail.AccountMailService accountMailService;
    @InjectMocks
    private BusinessEntityServiceImpl service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(null); // unrestricted
    }

    @Test
    void createBusinessWithOwner_grantsRoleThroughMembershipOnly() {
        Business business = Business.builder().build();
        Business saved = Business.builder().id(1L).build();
        BusinessEntity entity = new BusinessEntity();
        User owner = new User();
        owner.setId(2L);
        Role ownerRole = new Role();
        ownerRole.setId(3L);
        when(mapper.toEntity(business)).thenReturn(entity);
        when(businessEntityRepository.save(entity)).thenReturn(entity);
        when(mapper.toDomain(entity)).thenReturn(saved);
        when(userService.getUserByEmail("owner@example.test")).thenReturn(Optional.of(owner));
        when(roleService.getRoleByName("BUSINESS_OWNER")).thenReturn(Optional.of(ownerRole));

        assertSame(saved, service.createBusinessWithOwner(business, "Owner", "owner@example.test", null, null));

        verify(employeeService).createEmployee(argThat(employee ->
                Long.valueOf(1L).equals(employee.getBusinessId())
                        && Long.valueOf(2L).equals(employee.getUserId())
                        && Long.valueOf(3L).equals(employee.getRoleId())));
        verify(userService, never()).assignRole(anyLong(), anyLong());
        verify(businessAuthorization).requirePlatformAdmin();
    }

    @Test
    void findAll_ReturnsBusinessList() {
        BusinessEntity entity1 = new BusinessEntity();
        BusinessEntity entity2 = new BusinessEntity();

        Business business1 = Business.builder().id(1L).businessName("A").build();
        Business business2 = Business.builder().id(2L).businessName("B").build();
        when(businessEntityRepository.findAll()).thenReturn(Arrays.asList(entity1, entity2));

        when(mapper.toDomain(entity1)).thenReturn(business1);
        when(mapper.toDomain(entity2)).thenReturn(business2);
        List<Business> result = service.findAll();
        result.sort(Comparator.comparingLong(Business::getId));
        /*assertEquals(1L, result.get(0).getId());
        assertEquals("A", result.get(0).getBusinessName());
        assertEquals(2L, result.get(1).getId());
        assertEquals("B", result.get(1).getBusinessName());*/
    }

    @Test
    void deleteBusinessTypeById_CallsRepository() {
        Long id = 1L;
        service.deleteBusinessTypeById(id);
        verify(businessEntityRepository).deleteBusinessTypeById(id);
    }

    @Test
    void findById_ReturnsBusiness() {
        Long id = 1L;
        BusinessEntity entity = new BusinessEntity();
        Business business = Business.builder().id(id).businessName("A").build();
        when(businessEntityRepository.findById(id)).thenReturn(Optional.of(entity));
        when(mapper.toDomain(entity)).thenReturn(business);
        Optional<Business> result = service.findById(id);
        assertTrue(result.isPresent());
        assertEquals(business, result.get());
    }

    @Test
    void save_ReturnsSavedBusiness() {
        Business business = Business.builder().id(1L).businessName("A").build();
        BusinessEntity entity = new BusinessEntity();
        BusinessEntity savedEntity = new BusinessEntity();
        Business savedBusiness = Business.builder().id(1L).businessName("A").build();
        when(mapper.toEntity(business)).thenReturn(entity);
        when(businessEntityRepository.save(entity)).thenReturn(savedEntity);
        when(mapper.toDomain(savedEntity)).thenReturn(savedBusiness);
        Business result = service.save(business);
        assertEquals(savedBusiness, result);
        verify(businessAuthorization).require(1L, "business.update");
    }

    @Test
    void saveDoesNotWriteWithoutUpdatePermissionInTargetBusiness() {
        Business business = Business.builder().id(1L).build();
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).require(1L, "business.update");

        assertThrows(AccessDeniedException.class, () -> service.save(business));
        verifyNoInteractions(businessEntityRepository);
    }

    @Test
    void search_ReturnsBusinessList() {
        String keyword = "test";
        BusinessEntity entity = new BusinessEntity();
        Business business = Business.builder().id(1L).businessName("Test Business").build();
        when(businessEntityRepository.findByNameContaining(keyword)).thenReturn(Arrays.asList(entity));
        when(mapper.toDomain(entity)).thenReturn(business);
        List<Business> result = service.search(keyword);
        assertEquals(1, result.size());
        assertEquals(business, result.get(0));
    }
}
