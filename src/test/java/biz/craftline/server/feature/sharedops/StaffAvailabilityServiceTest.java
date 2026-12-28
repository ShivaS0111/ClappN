package biz.craftline.server.feature.sharedops;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffAvailabilityServiceTest {
    @Test
    void acceptsOnlyPositivePricesWithTwoDecimals() {
        org.junit.jupiter.api.Assertions.assertEquals(new java.math.BigDecimal("450.50"),
                StaffAvailabilityService.validPrice(new java.math.BigDecimal("450.5")));
        for (String bad : new String[]{"0", "-1", "10.001", "10000000000"}) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> StaffAvailabilityService.validPrice(new java.math.BigDecimal(bad)));
        }
    }

    @Test
    void coversOnlyAppointmentsInsideTheShift() {
        LocalTime start = LocalTime.of(10, 0);
        LocalTime end = LocalTime.of(14, 0);
        assertTrue(StaffAvailabilityService.covers(LocalTime.of(10, 0), 30, start, end));
        assertTrue(StaffAvailabilityService.covers(LocalTime.of(13, 30), 30, start, end));
        assertFalse(StaffAvailabilityService.covers(LocalTime.of(9, 30), 30, start, end));
        assertFalse(StaffAvailabilityService.covers(LocalTime.of(13, 45), 30, start, end));
    }
}
