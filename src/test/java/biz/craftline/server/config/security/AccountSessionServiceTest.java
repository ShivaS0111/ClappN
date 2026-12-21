package biz.craftline.server.config.security;

import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RefreshTokenRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountSessionServiceTest {
    @Mock private UserRepository users;
    @Mock private RefreshTokenRepository refreshTokens;
    @Mock private JwtTokenProvider tokens;
    @InjectMocks private AccountSessionService sessions;

    @Test
    void acceptsOnlyCurrentAccountIdentityAndVersion() {
        when(tokens.readSessionIdentity("token")).thenReturn(new JwtTokenProvider.SessionIdentity("user@test.com", 1L, 2L));
        when(users.findSessionStateByEmail("user@test.com"))
                .thenReturn(Optional.of(new AccountSessionState(1L, 2, true, 1, true, true, true)),
                        Optional.of(new AccountSessionState(1L, 3, true, 1, true, true, true)),
                        Optional.of(new AccountSessionState(2L, 2, true, 1, true, true, true)));
        assertEquals(Optional.of("user@test.com"), sessions.authenticatedUsername("token"));
        assertTrue(sessions.authenticatedUsername("token").isEmpty());
        assertTrue(sessions.authenticatedUsername("token").isEmpty());
    }

    @ParameterizedTest
    @MethodSource("ineligibleAccounts")
    void rejectsIneligibleAccounts(AccountSessionState state) {
        when(tokens.readSessionIdentity("token")).thenReturn(new JwtTokenProvider.SessionIdentity("user@test.com", 1L, 2L));
        when(users.findSessionStateByEmail("user@test.com")).thenReturn(Optional.of(state));
        assertTrue(sessions.authenticatedUsername("token").isEmpty());
    }

    private static Stream<AccountSessionState> ineligibleAccounts() {
        return Stream.of(
                new AccountSessionState(1L, 2, false, 1, true, true, true),
                new AccountSessionState(1L, 2, true, 0, true, true, true),
                new AccountSessionState(1L, 2, true, 1, false, true, true),
                new AccountSessionState(1L, 2, true, 1, true, false, true),
                new AccountSessionState(1L, 2, true, 1, true, true, false));
    }

    @Test
    void revocationAdvancesVersionAndRevokesRefreshTokens() {
        UserEntity account = new UserEntity();
        account.setEmail("user@test.com");
        account.setSessionVersion(2);
        when(users.findByEmailForUpdate(account.getEmail())).thenReturn(Optional.of(account));
        sessions.revokeAll(account.getEmail());
        assertEquals(3, account.getSessionVersion());
        verify(refreshTokens).revokeAllByUsername(account.getEmail());
    }
}
