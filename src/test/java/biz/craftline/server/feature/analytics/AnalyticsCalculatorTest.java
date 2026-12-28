package biz.craftline.server.feature.analytics;

import biz.craftline.server.feature.analytics.AnalyticsCalculator.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalyticsCalculatorTest {
    private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
    private static final LocalDate TO = LocalDate.of(2026, 12, 10);
    private static final Access ALL = new Access(true, true, true);

    private static Order order(long id, long store, Long customer, String day, int total, String status) {
        return new Order(id, store, customer, LocalDate.parse(day), BigDecimal.valueOf(total), status, "INR",
                false, false, "CASH", "PAYMENT_COMPLETED", null);
    }

    private static Customer customer(long id, long store, Long user, String city, String joined) {
        return new Customer(id, store, 1L, user, "Customer " + id, null, city, "Telangana", null, null, LocalDate.parse(joined));
    }

    private static Input input() {
        return new Input(
                List.of(new Store(1, "West", 1L, "IN", "INR"), new Store(2, "East", 1L, "IN", "INR")),
                List.of(order(1, 1, 10L, "2026-11-25", 100, "COMPLETED"),
                        order(2, 1, 10L, "2026-12-02", 200, "COMPLETED"),
                        order(3, 2, 11L, "2026-12-03", 100, "DELIVERED"),
                        order(4, 1, null, "2026-12-04", 300, "COMPLETED"),
                        order(5, 1, 12L, "2026-12-05", 50, "ORDER_ACCEPTED"),
                        new Order(6, 1, 12L, LocalDate.parse("2026-12-06"), BigDecimal.valueOf(80), "CANCELLED", "INR",
                                false, false, "CASH", "REFUNDED", BigDecimal.valueOf(80)),
                        new Order(7, 2, 12L, LocalDate.parse("2026-12-07"), BigDecimal.valueOf(60), "ORDER_PLACED", "INR",
                                false, true, "CASH", "PAYMENT_PENDING", null),
                        new Order(8, 2, 12L, LocalDate.parse("2026-12-07"), BigDecimal.valueOf(40), "FAILED", "INR",
                                false, false, "RAZORPAY", "PAYMENT_FAILED", null),
                        new Order(9, 2, 12L, LocalDate.parse("2026-12-07"), BigDecimal.valueOf(999), "COMPLETED", "USD",
                                false, false, "CASH", "PAYMENT_COMPLETED", null)),
                List.of(new Line(1, 1, 100, "Comb", 1, BigDecimal.valueOf(100)),
                        new Line(2, 1, 100, "Comb", 2, BigDecimal.valueOf(200)),
                        new Line(3, 3, 200, "Cut", 1, BigDecimal.valueOf(100)),
                        new Line(5, 1, 100, "Comb", 9, BigDecimal.valueOf(50))),
                List.of(customer(10, 1, 500L, "Hyderabad", "2026-11-01"), customer(11, 2, 500L, "hyderabad ", "2026-12-03"),
                        customer(12, 1, null, null, "2026-12-05")),
                List.of(new Offering("PRODUCT", 100, 1, "Comb", 3), new Offering("PRODUCT", 101, 1, "Brush", 0),
                        new Offering("SERVICE", 200, 2, "Cut", null)),
                List.of(new Booking(1, 2, LocalDate.parse("2026-12-03"), "COMPLETED", "STORE", 7L, "Asha", BigDecimal.valueOf(100)),
                        new Booking(2, 2, LocalDate.parse("2026-12-04"), "NO_SHOW", "HOME", null, null, BigDecimal.ZERO)),
                List.of(new Subscription(2, "ACTIVE", LocalDate.parse("2026-12-01"), false),
                        new Subscription(2, "ACTIVE", LocalDate.parse("2026-12-02"), true)));
    }

    private static AnalyticsReport report(Access access) {
        return new AnalyticsCalculator(input(), FROM, TO, null, "INR").build(List.of("INR", "USD"), access);
    }

    @Test
    void summarizesSalesAndComparesWithThePreviousPeriod() {
        AnalyticsReport r = report(ALL);
        assertEquals("2026-11-21", r.previousFrom());
        assertEquals("2026-11-30", r.previousTo());
        assertEquals("DAY", r.granularity());
        assertEquals(new BigDecimal("600.00"), r.kpis().revenue());
        assertEquals(500.0, r.kpis().revenueGrowth());
        assertEquals(7, r.kpis().orders());
        assertEquals(new BigDecimal("200.00"), r.kpis().averageOrderValue());
        assertEquals(1, r.kpis().refunds());
        assertEquals(new BigDecimal("80.00"), r.kpis().refundedAmount());
        assertEquals(10, r.sales().trend().size());
        assertEquals(new BigDecimal("100.00"), r.sales().trend().get(4).previousRevenue());
        assertEquals("PRODUCT", r.sales().byItemType().get(0).key());
    }

    @Test
    void groupsOrdersAndPayments() {
        AnalyticsReport r = report(ALL);
        assertEquals(3, r.orders().completed());
        assertEquals(2, r.orders().pending());
        assertEquals(2, r.orders().cancelled());
        assertEquals(1, r.payments().failed());
        assertEquals(1, r.payments().pending());
        assertEquals(1, r.payments().refunded());
        assertEquals("CASH", r.payments().methods().get(0).key());
    }

    @Test
    void ranksCatalogItemsAndFindsStockProblems() {
        var c = report(ALL).catalog();
        assertEquals("Comb", c.bestSellers().get(0).name());
        assertEquals(2, c.bestSellers().get(0).quantity());
        assertEquals(100.0, c.bestSellers().get(0).growth());
        assertEquals("Brush", c.leastSellers().get(0).name());
        assertEquals("Comb", c.lowStock().get(0).name());
        assertEquals("Brush", c.outOfStock().get(0).name());
    }

    @Test
    void countsTheSamePersonOnceAcrossStores() {
        var c = report(ALL).customers();
        assertEquals(2, c.total());
        assertEquals(1, c.newCustomers());
        assertEquals(2, c.active());
        assertEquals(1, c.returning());
        assertEquals(100.0, c.retentionRate());
        assertEquals(1, c.guestOrders());
        assertEquals(new BigDecimal("300.00"), c.top().get(0).spent());
        assertTrue(report(new Access(false, false, false)).customers().top().isEmpty());
    }

    @Test
    void reportsGeographyServicesAndBranches() {
        AnalyticsReport r = report(ALL);
        assertEquals(1, r.geography().cities().size());
        assertEquals(new BigDecimal("300.00"), r.geography().cities().get(0).revenue());
        assertEquals("India", r.geography().countries().get(0).name());
        assertEquals(1, r.services().completed());
        assertEquals(1, r.services().noShows());
        assertEquals("Asha", r.services().staff().get(0).name());
        assertEquals(1L, r.services().renewals());
        assertEquals("West", r.branches().get(0).store());
        assertNull(report(new Access(true, false, false)).services());
    }

    @Test
    void allTimeReportsHaveNoComparison() {
        AnalyticsReport r = new AnalyticsCalculator(input(), null, TO, "MONTH", "INR").build(List.of("INR"), ALL);
        assertNull(r.previousFrom());
        assertNull(r.kpis().revenueGrowth());
        assertEquals(new BigDecimal("700.00"), r.kpis().revenue());
        assertEquals(2, r.sales().trend().size());
    }

    @Test
    void rendersPdf() {
        byte[] pdf = AnalyticsPdf.render(report(ALL));
        assertEquals("%PDF", new String(pdf, 0, 4));
    }
}
