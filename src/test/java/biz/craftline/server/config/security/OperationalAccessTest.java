package biz.craftline.server.config.security;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperationalAccessTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final OperationalAccess access = new OperationalAccess(jdbc);

    @AfterEach
    void clear() { UserScopeContextHolder.clear(); }

    @Test
    void rejectsInactiveStoreWithoutHeaders() {
        assertThrows(IllegalStateException.class, () -> access.check(null, 3L));
    }

    @Test
    void activeStoreStillRequiresActiveOwner() {
        when(jdbc.queryForList(contains("FROM store"), eq(Long.class), eq(3L))).thenReturn(List.of(2L));
        assertThrows(IllegalStateException.class, () -> access.check(null, 3L));
    }

    @Test
    void revokedMembershipStopsAnAlreadyScopedWrite() {
        UserScopeContextHolder.set(UserScopeContext.builder().userId(7L).activeBusinessId(2L).build());
        when(jdbc.queryForList(contains("FROM business"), eq(Long.class), eq(2L))).thenReturn(List.of(2L));
        assertThrows(AccessDeniedException.class, () -> access.check(2L, null));
    }

    @Test
    void sharedCatalogCannotUseInactiveSelection() {
        UserScopeContextHolder.set(UserScopeContext.builder().activeStoreId(3L).build());
        assertThrows(IllegalStateException.class, access::checkCatalogWorkspace);
    }

    @Test
    void allowsUnassignedBookingButRejectsUnavailableStaff() {
        access.checkStaff(3L, null);
        assertThrows(IllegalArgumentException.class, () -> access.checkStaff(3L, 8L));
    }
}
