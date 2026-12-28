package biz.craftline.server.feature.ordermanagement.application.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisitLocationsTest {

    @Test
    void onlineServiceMatchesOnlyOnlineBookings() {
        assertEquals("ONLINE", VisitLocations.normalizeService("online"));
        assertEquals("ONLINE", VisitLocations.normalizeBooking("ONLINE"));
        assertTrue(VisitLocations.supports("ONLINE", "ONLINE"));
        assertFalse(VisitLocations.supports("ONLINE", "STORE"));
        assertFalse(VisitLocations.supports("BOTH", "ONLINE"));
        assertTrue(VisitLocations.supports("BOTH", "HOME"));
    }

    @Test
    void meetingLinkIsOptionalAndHiddenUntilConfirmed() {
        assertNull(VisitLocations.normalizeMeetingLink("  "));
        assertEquals("https://meet.example/room", VisitLocations.normalizeMeetingLink(" https://meet.example/room "));
        assertFalse(VisitLocations.customerSeesMeetingLink("BOOKING_PLACED"));
        assertTrue(VisitLocations.customerSeesMeetingLink("BOOKING_CONFIRMED"));
        assertTrue(VisitLocations.customerSeesMeetingLink("SESSION_IN_PROGRESS"));
        assertThrows(IllegalArgumentException.class, () -> VisitLocations.normalizeMeetingLink("x".repeat(501)));
    }
}
