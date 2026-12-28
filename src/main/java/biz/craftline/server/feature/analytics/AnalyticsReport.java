package biz.craftline.server.feature.analytics;

import java.math.BigDecimal;
import java.util.List;

public record AnalyticsReport(String from, String to, String previousFrom, String previousTo, String granularity,
                              String currency, List<String> currencies, List<StoreRef> stores,
                              Kpis kpis, Sales sales, Orders orders, Catalog catalog, Customers customers,
                              Payments payments, Geography geography, Services services, List<Branch> branches) {
    public record StoreRef(long id, String name) {}
    public record Slice(String key, long count, BigDecimal amount) {}
    public record Point(String period, long orders, BigDecimal revenue, BigDecimal previousRevenue) {}
    public record Kpis(BigDecimal revenue, Double revenueGrowth, long orders, Double ordersGrowth, long sales,
                       BigDecimal averageOrderValue, Double averageOrderValueGrowth, long customers,
                       long products, long services, long refunds, BigDecimal refundedAmount) {}
    public record Sales(BigDecimal revenue, BigDecimal previousRevenue, Double growth, List<Point> trend,
                        List<Slice> byPaymentMethod, List<Slice> byItemType, List<Slice> byChannel) {}
    public record Orders(long total, long pending, long completed, long cancelled, long returned, long other,
                         List<Slice> statuses) {}
    public record Item(String type, long id, long storeId, String store, String name, long quantity, long orders,
                       BigDecimal revenue, BigDecimal previousRevenue, Double growth, Integer stock) {}
    public record Stock(long id, long storeId, String store, String name, int available) {}
    public record Catalog(List<Item> items, List<Item> bestSellers, List<Item> leastSellers,
                          List<Stock> lowStock, List<Stock> outOfStock, int lowStockThreshold) {}
    public record TopCustomer(long id, String name, String store, long orders, BigDecimal spent) {}
    public record Customers(long total, long newCustomers, long active, long returning, Double retentionRate,
                            long guestOrders, List<Point> acquisition, List<TopCustomer> top) {}
    public record Payments(List<Slice> methods, long successful, BigDecimal successfulAmount, long failed,
                           BigDecimal failedAmount, long pending, BigDecimal pendingAmount, long refunded,
                           BigDecimal refundedAmount) {}
    public record Place(String name, long customers, long orders, BigDecimal revenue) {}
    public record Geography(List<Place> countries, List<Place> states, List<Place> cities, List<Place> pincodes,
                            long customersWithoutLocation) {}
    public record Staff(Long id, String name, long bookings, long completed, BigDecimal revenue) {}
    public record Services(long bookings, long open, long completed, long cancelled, long noShows,
                           List<Slice> statuses, List<Slice> locations, List<Staff> staff,
                           Long activeSubscriptions, Long newSubscriptions, Long renewals) {}
    public record Branch(long storeId, String store, long orders, long sales, BigDecimal revenue,
                         BigDecimal averageOrderValue, Double growth, long bookings, long customers) {}
}
