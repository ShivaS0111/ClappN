package biz.craftline.server.config.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BusinessActionAuthorizationTest {
    private final UserScopeResolver scopeResolver = mock(UserScopeResolver.class);
    private final BusinessActionAuthorization authorization = new BusinessActionAuthorization(scopeResolver);

    @AfterEach
    void clearScope() {
        UserScopeContextHolder.clear();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 10L)
    void requiresActionPermissionInTargetEvenWhenRequestHasPermission(Long selectedBusiness) {
        UserScopeContextHolder.set(UserScopeContext.builder().email("user@example.test")
                .activeBusinessId(selectedBusiness).roles(List.of("SYSTEM_ADMIN"))
                .permissions(Set.of("user.update")).accessibleBusinessIds(List.of(10L, 20L)).build());
        when(scopeResolver.resolve("user@example.test", null, 20L)).thenReturn(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(10L, 20L)).permissions(Set.of("user.read")).build());

        assertThrows(AccessDeniedException.class, () -> authorization.require(20L, "user.update"));
        assertDoesNotThrow(() -> authorization.require(20L, "user.read"));
    }

    @Test
    void usesPermissionSnapshotForTheSelectedTargetBusiness() {
        UserScopeContextHolder.set(UserScopeContext.builder().activeBusinessId(10L)
                .accessibleBusinessIds(List.of(10L)).permissions(Set.of("user.update")).build());

        assertDoesNotThrow(() -> authorization.require(10L, "user.update"));
        verifyNoInteractions(scopeResolver);
    }

    @Test
    void acceptsEitherCompletionPermissionOnlyInTheTargetBusiness() {
        UserScopeContextHolder.set(UserScopeContext.builder().email("user@example.test").activeBusinessId(10L)
                .accessibleBusinessIds(List.of(10L, 20L)).permissions(Set.of("order.update")).build());
        when(scopeResolver.resolve("user@example.test", null, 20L)).thenReturn(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(20L)).permissions(Set.of("order.complete")).build());
        when(scopeResolver.resolve("user@example.test", null, 30L)).thenReturn(UserScopeContext.builder()
                .accessibleBusinessIds(List.of(30L)).permissions(Set.of("order.read")).build());

        assertDoesNotThrow(() -> authorization.requireAny(20L, "order.complete", "order.update"));
        assertThrows(AccessDeniedException.class, () -> authorization.requireAny(30L, "order.complete", "order.update"));
    }

    @Test
    void permitsUnrestrictedAccountAndRejectsMissingContext() {
        assertThrows(AccessDeniedException.class, () -> authorization.require(10L, "user.create"));
        assertThrows(AccessDeniedException.class, authorization::requirePlatformAdmin);

        UserScopeContextHolder.set(UserScopeContext.builder().unrestricted(true).build());
        assertDoesNotThrow(() -> authorization.require(10L, "user.create"));
        assertDoesNotThrow(authorization::requirePlatformAdmin);
        verifyNoInteractions(scopeResolver);
    }
}
