package biz.craftline.server.feature.businessstore.api.dto;

import java.math.BigDecimal;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO for store dashboard metrics.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreMetricsDTO {
    
    public record Revenue(BigDecimal total, int orders) {
        public Revenue combine(Revenue other) {
            return new Revenue(total.add(other.total), orders + other.orders);
        }
    }

    private Map<String, Revenue> todayByCurrency;
    private Map<String, Revenue> lastSevenDaysByCurrency;
    private Map<String, Revenue> monthByCurrency;
    // Compatibility totals cover only the current store currency.
    private String currencyCode;
    private double todayRevenue;
    private int todayOrders;
    private int activeCustomers;
    private int totalProducts;
    private int lowStockItems;
    private int pendingOrders;
    private double monthlyRevenue;
    private double monthlyGrowth;
    private int totalEmployees;
}

