package biz.craftline.server.feature.sharedops;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class StoreHoursTest {
    @Test
    void parsesCommonHourTextAndFallsBackWhenBlank() {
        var parsed = StoreHours.parse("Mon-Sat: 9 AM - 6 PM");
        assertEquals(LocalTime.of(9, 0), parsed.start());
        assertEquals(LocalTime.of(18, 0), parsed.end());
        assertTrue(parsed.contains(LocalTime.of(10, 0), 30));
        assertFalse(parsed.contains(LocalTime.of(17, 45), 30));

        var clock = StoreHours.parse("09:30-17:00");
        assertEquals(LocalTime.of(9, 30), clock.start());
        assertEquals(LocalTime.of(17, 0), clock.end());

        var fallback = StoreHours.parse("open daily");
        assertEquals(StoreHours.DEFAULT_START, fallback.start());
        assertEquals(StoreHours.DEFAULT_END, fallback.end());
    }
}
