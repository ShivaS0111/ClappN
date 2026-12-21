package biz.craftline.server.feature.usermanagement.domain.service;

import biz.craftline.server.config.security.AccountSessionService;
import biz.craftline.server.config.security.JwtTokenProvider;
import biz.craftline.server.feature.usermanagement.domain.model.AuthUser;
import biz.craftline.server.feature.usermanagement.domain.model.TokenInfo;
import biz.craftline.server.feature.usermanagement.infra.entity.RefreshTokenEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RefreshTokenRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationSessionServiceTest {
    private static final String EMAIL = "employee@test.com";
    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserRepository users;
    @Mock private RefreshTokenRepository refreshTokens;
    @Mock private UserService userService;
    @Mock private RBACService rbac;
    @Mock private JwtTokenProvider tokens;
    @Mock private AccountSessionService accountSessions;
    @InjectMocks private AuthenticationSessionService sessions;
    private UserEntity account;
    private RefreshTokenEntity previous;

    @BeforeEach
    void setUp() {
        account = new UserEntity();
        account.setId(1L);
        account.setEmail(EMAIL);
        account.setVerified(1);
        account.setSessionVersion(2);
        previous = new RefreshTokenEntity("old", EMAIL, LocalDateTime.now().plusDays(1), 1L, 2);
        when(refreshTokens.findUsernameByToken("old")).thenReturn(Optional.of(EMAIL));
        when(users.findByEmailForUpdate(EMAIL)).thenReturn(Optional.of(account));
        when(refreshTokens.findByTokenForUpdate("old")).thenReturn(Optional.of(previous));
    }

    @Test
    void rotationPreservesTheCurrentSessionVersion() {
        AuthUser user = new AuthUser();
        user.setRoles(List.of("CASHIER"));
        user.setStoreIds(List.of(3L));
        user.setBusinessIds(List.of(4L));
        when(userService.getAuthUserByEmail(EMAIL)).thenReturn(user);
        when(rbac.getUserPermissions(EMAIL)).thenReturn(List.of());
        when(tokens.generateTokenWithClaims(EMAIL, List.of(), user.getRoles(), user.getStoreIds(),
                user.getBusinessIds(), 1L, 2L))
                .thenReturn(TokenInfo.builder().token("access").refreshToken("new").build());
        assertEquals("access", sessions.refresh("old").orElseThrow().getToken());
        assertTrue(previous.isRevoked());
        assertEquals("new", previous.getReplacedBy());
        verify(refreshTokens).save(argThat(row -> row.getSessionVersion() == 2 && row.getToken().equals("new")));
    }

    @Test
    void oldGenerationCannotRefreshOrRevokeNewSessions() {
        account.setSessionVersion(3);
        previous.setRevoked(true);
        previous.setReplacedBy("rotated");
        assertTrue(sessions.refresh("old").isEmpty());
        sessions.logout("old");
        verifyNoInteractions(accountSessions, tokens);
    }

    @Test
    void refreshTokenFromEarlierAccountCannotRevokeItsReplacement() {
        account.setId(9L);
        previous.setRevoked(true);
        previous.setReplacedBy("rotated");
        assertTrue(sessions.refresh("old").isEmpty());
        sessions.logout("old");
        verifyNoInteractions(accountSessions, tokens);
    }

    @Test
    void blockedAccountCannotRefresh() {
        account.setCredentialsNonExpired(false);
        assertTrue(sessions.refresh("old").isEmpty());
        verify(accountSessions).revokeLocked(account);
        verifyNoInteractions(tokens);
    }

    @Test
    void reuseWithinCurrentGenerationRevokesTheSessions() {
        previous.setRevoked(true);
        previous.setReplacedBy("rotated");
        assertTrue(sessions.refresh("old").isEmpty());
        verify(accountSessions).revokeLocked(account);
    }
}
