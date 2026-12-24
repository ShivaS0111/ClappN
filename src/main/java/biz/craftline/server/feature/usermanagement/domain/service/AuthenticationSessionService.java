package biz.craftline.server.feature.usermanagement.domain.service;

import biz.craftline.server.config.security.AccountSessionService;
import biz.craftline.server.config.security.AccountSessionState;
import biz.craftline.server.config.security.JwtTokenProvider;
import biz.craftline.server.feature.usermanagement.api.dto.LoginRequest;
import biz.craftline.server.feature.usermanagement.api.dto.LoginResponse;
import biz.craftline.server.feature.usermanagement.domain.model.AuthUser;
import biz.craftline.server.feature.usermanagement.domain.model.TokenInfo;
import biz.craftline.server.feature.usermanagement.infra.entity.RefreshTokenEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.feature.usermanagement.infra.repository.RefreshTokenRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.security.auth.login.AccountLockedException;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthenticationSessionService {
    private final AuthenticationManager authenticationManager;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final UserService userService;
    private final RBACService rbacService;
    private final JwtTokenProvider tokenProvider;
    private final AccountSessionService accountSessions;

    @Transactional
    public LoginResponse login(LoginRequest request) throws AccountLockedException {
        // All issuance, rotation and revocation acquire the account lock first.
        UserEntity account = users.findByEmailForUpdate(request.getUsername())
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
        var authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
        if (account.getVerified() == 0) {
            throw new AccountLockedException("Account not verified");
        }
        if (!authentication.isAuthenticated() || !AccountSessionState.from(account).canAuthenticate()) {
            throw new BadCredentialsException("Invalid username or password");
        }
        AuthUser user = userService.getAuthUserByEmail(account.getEmail());
        TokenInfo tokenInfo = issue(account, user);
        return new LoginResponse(user, tokenInfo);
    }

    @Transactional
    public Optional<TokenInfo> refresh(String token) {
        Optional<UserEntity> owner = refreshTokens.findUsernameByToken(token).flatMap(users::findByEmailForUpdate);
        if (owner.isEmpty()) return Optional.empty();
        UserEntity account = owner.get();
        Optional<RefreshTokenEntity> stored = refreshTokens.findByTokenForUpdate(token);
        if (stored.isEmpty()) return Optional.empty();
        RefreshTokenEntity previous = stored.get();
        if (!belongsToCurrentSession(previous, account)) return Optional.empty();
        if (!AccountSessionState.from(account).canAuthenticate()) {
            accountSessions.revokeLocked(account);
            return Optional.empty();
        }
        if (previous.isRevoked()) {
            // Only reuse of a rotated token from the current generation invalidates current sessions.
            if (previous.getReplacedBy() != null) {
                accountSessions.revokeLocked(account);
                log.warn("Refresh token reuse detected for user {}. Revoked current sessions.", account.getEmail());
            }
            return Optional.empty();
        }
        if (previous.getExpiresAt().isBefore(LocalDateTime.now())) {
            previous.setRevoked(true);
            return Optional.empty();
        }

        AuthUser user = userService.getAuthUserByEmail(account.getEmail());
        TokenInfo next = issue(account, user);
        previous.setRevoked(true);
        previous.setReplacedBy(next.getRefreshToken());
        return Optional.of(next);
    }

    @Transactional
    public String logout(String token) {
        Optional<UserEntity> owner = refreshTokens.findUsernameByToken(token).flatMap(users::findByEmailForUpdate);
        if (owner.isEmpty()) return null;
        UserEntity account = owner.get();
        refreshTokens.findByTokenForUpdate(token)
                .filter(row -> belongsToCurrentSession(row, account))
                .filter(row -> row.getExpiresAt().isAfter(LocalDateTime.now()))
                .ifPresent(row -> accountSessions.revokeLocked(account));
        return account.getEmail();
    }

    private boolean belongsToCurrentSession(RefreshTokenEntity token, UserEntity account) {
        return Objects.equals(token.getUserId(), account.getId())
                && token.getSessionVersion() == account.getSessionVersion();
    }

    private TokenInfo issue(UserEntity account, AuthUser user) {
        var permissions = rbacService.getUserPermissions(account.getEmail());
        user.setPermissions(permissions);
        TokenInfo token = tokenProvider.generateTokenWithClaims(account.getEmail(), permissions, user.getRoles(),
                user.getStoreIds(), user.getBusinessIds(), account.getId(), account.getSessionVersion());
        refreshTokens.save(new RefreshTokenEntity(token.getRefreshToken(), account.getEmail(),
                LocalDateTime.now().plusDays(30), account.getId(), account.getSessionVersion()));
        return token;
    }
}
