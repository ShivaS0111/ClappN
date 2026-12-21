package biz.craftline.server.config.security;

import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;

/** Minimal persisted account state needed to authorize an authenticated session. */
public record AccountSessionState(Long id, long sessionVersion, boolean enabled, int verified,
                                  boolean accountNonLocked, boolean accountNonExpired,
                                  boolean credentialsNonExpired) {
    public static AccountSessionState from(UserEntity account) {
        return new AccountSessionState(account.getId(), account.getSessionVersion(), account.isEnabled(),
                account.getVerified(), account.isAccountNonLocked(), account.isAccountNonExpired(),
                account.isCredentialsNonExpired());
    }

    public boolean canAuthenticate() {
        return enabled && verified != 0 && accountNonLocked && accountNonExpired && credentialsNonExpired;
    }
}
