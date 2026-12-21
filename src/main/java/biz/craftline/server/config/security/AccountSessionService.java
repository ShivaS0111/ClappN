package biz.craftline.server.config.security;

import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RefreshTokenRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AccountSessionService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final JwtTokenProvider tokenProvider;

    @Transactional(readOnly = true)
    public Optional<String> authenticatedUsername(String jwt) {
        try {
            JwtTokenProvider.SessionIdentity identity = tokenProvider.readSessionIdentity(jwt);
            if (identity.username() == null || identity.userId() == null || identity.sessionVersion() == null) {
                return Optional.empty();
            }
            return users.findSessionStateByEmail(identity.username())
                    .filter(AccountSessionState::canAuthenticate)
                    .filter(state -> Objects.equals(state.id(), identity.userId())
                            && state.sessionVersion() == identity.sessionVersion())
                    .map(state -> identity.username());
        } catch (JwtException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /** Caller holds the user row lock in the same transaction as token issuance or account mutation. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeLocked(UserEntity account) {
        account.setSessionVersion(Math.addExact(account.getSessionVersion(), 1));
        refreshTokens.revokeAllByUsername(account.getEmail());
    }

    @Transactional
    public void revokeAll(String email) {
        users.findByEmailForUpdate(email).ifPresent(this::revokeLocked);
    }
}
