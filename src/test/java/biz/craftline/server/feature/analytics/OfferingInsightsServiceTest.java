package biz.craftline.server.feature.analytics;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.analytics.OfferingInsights.Event;
import biz.craftline.server.feature.analytics.OfferingInsightsService.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OfferingInsightsServiceTest {
    private final LocalDate today = LocalDate.of(2026, 12, 28);
    private final LocalDate from = LocalDate.of(2026, 12, 1);

    @Test
    void countsSettledSalesAndTodaysLiveOrders() {
        Map<Long, Acc> activity = new HashMap<>();
        List<Event> events = new ArrayList<>();
        OfferingInsightsService.addSales(List.of(
                new Line(1, 10, today, "COMPLETED", false, 2, new BigDecimal("50"), "INR"),
                new Line(1, 10, today, "COMPLETED", false, 1, new BigDecimal("25"), "INR"),
                new Line(2, 10, today, "BLOCKED", false, 4, new BigDecimal("100"), "INR"),
                new Line(3, 10, today, "CANCELLED", false, 1, new BigDecimal("25"), "INR"),
                new Line(4, 11, LocalDate.of(2026, 11, 1), "COMPLETED", false, 1, BigDecimal.TEN, "INR")),
                from, today, today, activity, events);
        var row = activity.get(10L).build(10);
        assertEquals(1, row.orders());
        assertEquals(3, row.quantity());
        assertEquals(new BigDecimal("75.00"), row.revenue().get("INR"));
        assertFalse(activity.containsKey(11L));
        assertEquals(List.of(new Event(1, 10), new Event(2, 10)), events);
    }

    @Test
    void countsBookingsWithoutCancellations() {
        Map<Long, Acc> activity = new HashMap<>();
        List<Event> events = new ArrayList<>();
        OfferingInsightsService.addBookings(List.of(
                new Visit(1, 5, today, "SERVICE_COMPLETED"),
                new Visit(2, 5, today, "CANCELLED"),
                new Visit(3, 5, today.plusDays(2), "BOOKING_CONFIRMED")),
                from, today, today, activity, events);
        var row = activity.get(5L).build(5);
        assertEquals(1, row.bookings());
        assertEquals(1, row.completedBookings());
        assertEquals(1, row.upcomingBookings());
        assertEquals(List.of(new Event(1, 5)), events);
    }

    @Test
    void rejectsStoresOutsideTheCallersScope() {
        var db = mock(NamedParameterJdbcTemplate.class);
        var security = mock(SecurityContextService.class);
        doThrow(new AccessDeniedException("no")).when(security).validateStoreAccessForAll(List.of(9L));
        var service = new OfferingInsightsService(db, security);
        assertThrows(AccessDeniedException.class, () -> service.insights(Kind.PRODUCT, List.of(9L), null, null, null));
        verifyNoInteractions(db);
    }
}
