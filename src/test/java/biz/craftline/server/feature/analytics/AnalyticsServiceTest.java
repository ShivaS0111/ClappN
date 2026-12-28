package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnalyticsServiceTest {
    private final NamedParameterJdbcTemplate db = mock(NamedParameterJdbcTemplate.class);
    private final SecurityContextService security = mock(SecurityContextService.class);
    private final AnalyticsService service = new AnalyticsService(db, security);

    @AfterEach
    void clear() {
        UserScopeContextHolder.clear();
    }

    @Test
    void rejectsStoresOutsideTheCallersScope() {
        doThrow(new AccessDeniedException("denied")).when(security).validateStoreAccess(9L);
        assertThrows(AccessDeniedException.class, () -> service.report(null, 9L, null, null, null, null));
        verifyNoInteractions(db);
    }

    @Test
    void returnsAnEmptyReportWithoutAccessibleStores() {
        when(security.getAccessibleStoreIds()).thenReturn(List.of());
        assertTrue(service.report(null, null, "2026-12-01", "2026-12-07", null, null).stores().isEmpty());
        UserScopeContextHolder.set(UserScopeContext.builder().userId(1L).workspaceStoreIds(List.of()).build());
        when(security.getAccessibleStoreIds()).thenReturn(List.of(3L));
        assertTrue(service.report(4L, null, null, null, null, null).stores().isEmpty());
        verifyNoInteractions(db);
    }

    @Test
    void rejectsInvalidDates() {
        assertThrows(IllegalArgumentException.class, () -> service.report(null, null, "2026-12-08", "2026-12-07", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.report(null, null, "yesterday", null, null, null));
    }
}
