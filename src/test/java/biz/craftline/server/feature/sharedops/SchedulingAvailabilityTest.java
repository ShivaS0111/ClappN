package biz.craftline.server.feature.sharedops;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SchedulingAvailabilityTest {
    @Test
    void checkingCustomerSlotsOnlyReadsLiveHolds() {
        var db = mock(NamedParameterJdbcTemplate.class);
        var service = new SchedulingService(db, null, null);
        assertFalse(service.occupiedByHold(1L, LocalDate.of(2030, 6, 2), LocalTime.NOON, 30, 5L));
        verify(db).queryForObject(contains("expires_at>NOW()"), any(MapSqlParameterSource.class), eq(Integer.class));
        verifyNoMoreInteractions(db);
    }
}
