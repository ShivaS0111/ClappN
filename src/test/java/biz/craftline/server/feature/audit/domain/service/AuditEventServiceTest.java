package biz.craftline.server.feature.audit.domain.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.audit.infra.entity.AuditEventEntity;
import biz.craftline.server.feature.audit.infra.repository.AuditEventRepository;
import biz.craftline.server.feature.membership.infra.entity.MembershipEntity;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditEventServiceTest {

    @Mock private AuditEventRepository repository;
    @Mock private SecurityContextService securityContextService;
    @Mock private MembershipRepository membershipRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private AuditEventService service;

    @AfterEach
    void tearDown() {
        UserScopeContextHolder.clear();
    }

    @Test
    void recordPersistsActorAndWorkspace() {
        UserScopeContextHolder.set(UserScopeContext.builder()
                .userId(9L)
                .email("cashier@test.com")
                .activeBusinessId(252L)
                .activeStoreId(454L)
                .roles(List.of("CASHIER"))
                .permissions(java.util.Set.of("order.create"))
                .build());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        service.record("POST /api/orders/new", AuditEventService.OUTCOME_SUCCESS,
                "orders", null, "POST", "/api/orders/new", 200, null);

        ArgumentCaptor<AuditEventEntity> captor = ArgumentCaptor.forClass(AuditEventEntity.class);
        verify(repository).save(captor.capture());
        AuditEventEntity saved = captor.getValue();
        assertEquals(9L, saved.getActorUserId());
        assertEquals("cashier@test.com", saved.getActorEmail());
        assertEquals(252L, saved.getBusinessId());
        assertEquals(454L, saved.getStoreId());
        assertEquals("SUCCESS", saved.getOutcome());
    }

    @Test
    void recordAuthPersistsLoginFailureWithoutPassword() {
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));

        UserEntity user = new UserEntity();
        user.setId(214L);
        when(userRepository.findByEmail("user@test.com")).thenReturn(Optional.of(user));

        service.recordAuth("AUTH_LOGIN", AuditEventService.OUTCOME_FAILURE,
                "user@test.com", null, "Invalid username or password");

        ArgumentCaptor<AuditEventEntity> captor = ArgumentCaptor.forClass(AuditEventEntity.class);
        verify(repository).save(captor.capture());
        assertEquals("AUTH_LOGIN", captor.getValue().getAction());
        assertEquals("user@test.com", captor.getValue().getActorEmail());
        assertEquals(214L, captor.getValue().getActorUserId());
        assertEquals("Invalid username or password", captor.getValue().getDetail());
    }

    @Test
    void listVisibleUsesAccessibleBusinessesAndMemberActors() {
        when(securityContextService.isSystemAdmin()).thenReturn(false);
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(252L));
        when(securityContextService.getCurrentUserId()).thenReturn(206L);
        when(membershipRepository.findByBusinessIdIn(List.of(252L)))
                .thenReturn(List.of(MembershipEntity.builder().userId(214L).businessId(252L).build()));
        when(repository.findVisibleForBusinesses(eq(List.of(252L)), any(), any(Pageable.class)))
                .thenReturn(List.of(AuditEventEntity.builder().id(1L).action("AUTH_LOGIN").outcome("SUCCESS").build()));

        var rows = service.listVisible(50);
        assertEquals(1, rows.size());
        assertEquals("AUTH_LOGIN", rows.get(0).getAction());
        verify(repository).findVisibleForBusinesses(eq(List.of(252L)), argThat(ids ->
                ids.contains(206L) && ids.contains(214L)), any(Pageable.class));
    }

    @Test
    void listVisibleAppliesInclusiveDayRangeWithinScope() {
        when(securityContextService.isSystemAdmin()).thenReturn(false);
        when(securityContextService.getAccessibleBusinessIds()).thenReturn(List.of(252L));
        when(securityContextService.getCurrentUserId()).thenReturn(206L);
        when(membershipRepository.findByBusinessIdIn(List.of(252L))).thenReturn(List.of());
        when(repository.findVisibleForBusinessesBetween(eq(List.of(252L)), any(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(AuditEventEntity.builder().id(2L).action("AUTH_LOGIN").outcome("SUCCESS").build()));

        var rows = service.listVisible(50, java.time.LocalDate.of(2026, 12, 28), java.time.LocalDate.of(2026, 12, 27));
        assertEquals(1, rows.size());
        verify(repository).findVisibleForBusinessesBetween(eq(List.of(252L)), argThat(ids -> ids.contains(206L)),
                eq(java.time.LocalDateTime.of(2026, 12, 27, 0, 0)), eq(java.time.LocalDateTime.of(2026, 12, 29, 0, 0)),
                any(Pageable.class));
        verify(repository, never()).findAllBetween(any(), any(), any());
    }
}
