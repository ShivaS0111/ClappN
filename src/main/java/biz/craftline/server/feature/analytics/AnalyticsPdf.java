package biz.craftline.server.feature.analytics;

import biz.craftline.server.feature.analytics.AnalyticsReport.*;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

final class AnalyticsPdf {
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
    private static final Font HEADING = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13);
    private static final Font HEAD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font BODY = FontFactory.getFont(FontFactory.HELVETICA, 9);

    private final Document document = new Document(PageSize.A4, 36, 36, 36, 36);
    private final AnalyticsReport report;

    private AnalyticsPdf(AnalyticsReport report) {
        this.report = report;
    }

    static byte[] render(AnalyticsReport report) {
        return new AnalyticsPdf(report).write();
    }

    private byte[] write() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfWriter.getInstance(document, out);
        document.open();
        document.add(new Paragraph("Analytics report", TITLE));
        String range = report.from() == null ? "All time up to " + report.to() : report.from() + " to " + report.to();
        document.add(new Paragraph(range + "  |  Currency " + report.currency(), BODY));
        document.add(new Paragraph("Stores: " + String.join(", ", report.stores().stream().map(StoreRef::name).toList()), BODY));

        Kpis k = report.kpis();
        table("Key metrics", List.of("Metric", "Value"), List.of(
                row("Total sales", money(k.revenue())), row("Sales growth", percent(k.revenueGrowth())),
                row("Total orders", k.orders()), row("Completed sales", k.sales()),
                row("Average order value", money(k.averageOrderValue())), row("Total customers", k.customers()),
                row("Products listed", k.products()), row("Services listed", k.services()),
                row("Refunds", k.refunds() + " (" + money(k.refundedAmount()) + ")")));
        table("Revenue trend", List.of("Period", "Sales", "Revenue", "Previous period"), report.sales().trend().stream()
                .filter(p -> p.orders() > 0 || (p.previousRevenue() != null && p.previousRevenue().signum() > 0))
                .map(p -> row(p.period(), p.orders(), money(p.revenue()), p.previousRevenue() == null ? "-" : money(p.previousRevenue()))).toList());
        slices("Revenue by payment method", report.sales().byPaymentMethod());
        slices("Revenue by item type", report.sales().byItemType());
        slices("Revenue by channel", report.sales().byChannel());

        Orders o = report.orders();
        table("Orders", List.of("Metric", "Count"), List.of(row("Total", o.total()), row("Pending", o.pending()),
                row("Completed", o.completed()), row("Cancelled", o.cancelled()), row("Returned", o.returned())));
        slices("Order status distribution", o.statuses());

        Catalog c = report.catalog();
        items("Best sellers", c.bestSellers());
        items("Least sellers", c.leastSellers());
        stock("Low stock", c.lowStock());
        stock("Out of stock", c.outOfStock());

        Customers u = report.customers();
        table("Customers", List.of("Metric", "Value"), List.of(row("Total", u.total()), row("New", u.newCustomers()),
                row("Active", u.active()), row("Returning", u.returning()), row("Retention rate", percent(u.retentionRate())),
                row("Guest sales", u.guestOrders())));
        table("Top customers", List.of("Customer", "Store", "Orders", "Spent"), u.top().stream()
                .map(t -> row(t.name(), t.store(), t.orders(), money(t.spent()))).toList());

        Payments p = report.payments();
        table("Payments", List.of("Status", "Count", "Amount"), List.of(row("Successful", p.successful(), money(p.successfulAmount())),
                row("Failed", p.failed(), money(p.failedAmount())), row("Pending", p.pending(), money(p.pendingAmount())),
                row("Refunded", p.refunded(), money(p.refundedAmount()))));
        slices("Successful payments by method", p.methods());

        places("Sales by country", report.geography().countries());
        places("Sales by state", report.geography().states());
        places("Sales by city", report.geography().cities());

        Services s = report.services();
        if (s != null) {
            table("Bookings", List.of("Metric", "Count"), List.of(row("Total", s.bookings()), row("Open", s.open()),
                    row("Completed", s.completed()), row("Cancelled", s.cancelled()), row("No-shows", s.noShows())));
            table("Professionals", List.of("Professional", "Bookings", "Completed", "Revenue"), s.staff().stream()
                    .map(t -> row(t.name(), t.bookings(), t.completed(), money(t.revenue()))).toList());
            if (s.activeSubscriptions() != null) table("Subscriptions", List.of("Metric", "Count"), List.of(
                    row("Active", s.activeSubscriptions()), row("New", s.newSubscriptions()), row("Renewals", s.renewals())));
        }
        if (report.branches().size() > 1) table("Branches", List.of("Store", "Orders", "Revenue", "Average", "Growth"),
                report.branches().stream().map(b -> row(b.store(), b.orders(), money(b.revenue()), money(b.averageOrderValue()), percent(b.growth()))).toList());
        document.close();
        return out.toByteArray();
    }

    private void slices(String title, List<Slice> rows) {
        table(title, List.of("Name", "Count", "Amount"), rows.stream().map(s -> row(label(s.key()), s.count(), money(s.amount()))).toList());
    }

    private void items(String title, List<Item> rows) {
        table(title, List.of("Item", "Type", "Store", "Quantity", "Revenue"), rows.stream()
                .map(i -> row(i.name(), label(i.type()), i.store(), i.quantity(), money(i.revenue()))).toList());
    }

    private void stock(String title, List<Stock> rows) {
        table(title, List.of("Product", "Store", "Available"), rows.stream().limit(50).map(s -> row(s.name(), s.store(), s.available())).toList());
    }

    private void places(String title, List<Place> rows) {
        table(title, List.of("Location", "Customers", "Orders", "Revenue"), rows.stream().limit(20)
                .map(p -> row(p.name(), p.customers(), p.orders(), money(p.revenue()))).toList());
    }

    private void table(String title, List<String> headers, List<List<String>> rows) {
        Paragraph heading = new Paragraph(title, HEADING);
        heading.setSpacingBefore(14);
        heading.setSpacingAfter(6);
        document.add(heading);
        if (rows.isEmpty()) {
            document.add(new Paragraph("No data for this period.", BODY));
            return;
        }
        PdfPTable table = new PdfPTable(headers.size());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, HEAD));
            cell.setBackgroundColor(new Color(235, 238, 242));
            cell.setPadding(4);
            table.addCell(cell);
        }
        for (List<String> row : rows) for (String value : row) {
            PdfPCell cell = new PdfPCell(new Phrase(value, BODY));
            cell.setPadding(4);
            table.addCell(cell);
        }
        document.add(table);
    }

    private String money(BigDecimal value) {
        return report.currency() + " " + value.toPlainString();
    }

    private static String percent(Double value) {
        return value == null ? "-" : value + "%";
    }

    private static String label(String key) {
        String text = key.replace('_', ' ').toLowerCase(Locale.ROOT);
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static List<String> row(Object... values) {
        return java.util.Arrays.stream(values).map(String::valueOf).toList();
    }
}
