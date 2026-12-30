package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.feature.businessstore.api.dto.PublicBusinessSignupResponse;
import biz.craftline.server.feature.businessstore.api.request.PublicBusinessSignupRequest;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businesstype.domain.service.BusinessTypeService;
import biz.craftline.server.feature.employeemanagement.domain.service.EmployeeService;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicBusinessSignupServiceTest {

    @Mock private BusinessEntityJpaRepository businesses;
    @Mock private UserService userService;
    @Mock private EmployeeService employeeService;
    @Mock private BusinessTypeService businessTypeService;
    @Mock private AccountMailService accountMailService;
    @InjectMocks private PublicBusinessSignupService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "loginUrl", "http://localhost:5173/");
    }

    @Test
    void signupCreatesOwnerBusinessAndMembership() {
        PublicBusinessSignupRequest request = request();
        when(userService.getUserByEmail("owner@clinic.test")).thenReturn(Optional.empty());
        when(businesses.save(any(BusinessEntity.class))).thenAnswer(invocation -> {
            BusinessEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(44L);
            }
            return entity;
        });
        User savedOwner = new User();
        savedOwner.setId(9L);
        savedOwner.setEmail("owner@clinic.test");
        savedOwner.setFullName("Asha Rao");
        when(userService.createUserWithHashedPassword(any(User.class))).thenReturn(savedOwner);

        PublicBusinessSignupResponse response = service.signup(request);

        assertEquals(44L, response.getBusinessId());
        assertEquals("owner@clinic.test", response.getOwnerEmail());
        verify(employeeService).grantOwnerMembership(9L, 44L, "Asha Rao", "owner@clinic.test", "9876543210");
        ArgumentCaptor<BusinessEntity> captor = ArgumentCaptor.forClass(BusinessEntity.class);
        verify(businesses, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        assertEquals(1, captor.getAllValues().get(0).getStatus());
    }

    @Test
    void signupRejectsExistingEmail() {
        when(userService.getUserByEmail("owner@clinic.test")).thenReturn(Optional.of(new User()));
        assertThrows(IllegalArgumentException.class, () -> service.signup(request()));
        verify(businesses, never()).save(any());
        verify(employeeService, never()).grantOwnerMembership(any(), any(), any(), any(), any());
    }

    private static PublicBusinessSignupRequest request() {
        PublicBusinessSignupRequest request = new PublicBusinessSignupRequest();
        request.setBusinessName("Asha Clinic");
        request.setOwnerName("Asha Rao");
        request.setOwnerEmail("Owner@Clinic.test");
        request.setOwnerPhone("9876543210");
        request.setOwnerPassword("secret123");
        request.setBusinessType("Clinic");
        return request;
    }
}
