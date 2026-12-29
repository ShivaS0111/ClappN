package biz.craftline.server.feature.businessstore.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businessstore.domain.service.ProductsOfferedByStoreService;
import biz.craftline.server.feature.ordermanagement.application.service.OrderCatalogPriceResolver;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.domain.service.OrderService;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/store-product/{productId}")
@RequiredArgsConstructor
public class ProductDetailReadController {
    private final ProductsOfferedByStoreService products;
    private final OrderService orders;
    private final OrderCatalogPriceResolver priceResolver;
    private final SecurityContextService security;
    private final JdbcTemplate jdbc;

    public record Review(Long id, String displayName, int rating, String comment, LocalDateTime createdAt) {}
    public record ProductOrder(Long id, Long customerId, String customerName, LocalDateTime orderDate, String status,
                               String paymentStatus, String paymentMethod, int quantity, double lineAmount, String currencyCode) {}

    @GetMapping("/reviews")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<Review>>> reviews(@PathVariable Long productId) {
        findScopedProduct(productId);
        var result = jdbc.query("""
                SELECT id, display_name, rating, comment, created_at
                FROM store_product_review WHERE store_product_id = ?
                ORDER BY created_at DESC, id DESC
                """, (row, n) -> new Review(row.getLong("id"), row.getString("display_name"),
                row.getInt("rating"), row.getString("comment"), row.getObject("created_at", LocalDateTime.class)), productId);
        return APIResponse.ok(result);
    }

    @GetMapping("/orders")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<List<ProductOrder>>> orders(@PathVariable Long productId) {
        if (!security.hasPermission("store_product.read")) {
            throw new AccessDeniedException("Store product read permission is required");
        }
        var product = findScopedProduct(productId);
        Long storeId = product.getStoreId();
        // Saved allocations identify the offering even when legacy item IDs were catalog IDs.
        var allocated = jdbc.query("""
                SELECT DISTINCT a.order_item_id, l.product_id
                FROM order_allocated_lot a JOIN product_lot l ON l.id = a.product_lot_id
                JOIN order_items i ON i.id = a.order_item_id JOIN orders o ON o.id = i.order_id
                WHERE o.store_id = ? AND l.store_id = ?
                """, (row, n) -> Map.entry(row.getLong(1), row.getLong(2)), storeId, storeId);
        Map<Long, Set<Long>> allocations = new HashMap<>();
        allocated.forEach(entry -> allocations.computeIfAbsent(entry.getKey(), key -> new HashSet<>()).add(entry.getValue()));
        List<ProductOrder> result = new ArrayList<>();
        for (var order : orders.getOrdersByStoreId(storeId)) {
            if (order.getItems() == null) continue;
            List<OrderItem> lines = order.getItems().stream().filter(item -> {
                if (!Objects.equals(item.getItemType(), 1L)) return false;
                if (allocations.containsKey(item.getId())) return allocations.get(item.getId()).contains(productId);
                return item.getItemIId() != null && priceResolver.resolveProductOfferingId(storeId, item.getItemIId())
                        .filter(productId::equals).isPresent();
            }).toList();
            if (lines.isEmpty()) continue;
            int quantity = lines.stream().mapToInt(OrderItem::getQuantity).sum();
            double amount = lines.stream().mapToDouble(line -> line.getPrice() * line.getQuantity()
                    - Optional.ofNullable(line.getDiscountAmount()).orElse(0.0)).sum();
            var payment = order.getPaymentInfo();
            String paymentStatus = payment == null ? null : Optional.ofNullable(payment.getPaymentStatus()).orElse(payment.getStatus());
            String customerName = order.getBillingCustomer() == null ? null : order.getBillingCustomer().getName();
            result.add(new ProductOrder(order.getId(), order.getCustomerId(), customerName, order.getOrderDate(), order.getStatus(),
                    paymentStatus, payment == null ? null : payment.getPaymentMethod(), quantity, amount, order.getCurrencyCode()));
        }
        result.sort(Comparator.comparing(ProductOrder::orderDate, Comparator.nullsLast(Comparator.reverseOrder())));
        return APIResponse.ok(result);
    }

    private StoreOfferedProduct findScopedProduct(Long productId) {
        var product = products.findById(productId);
        if (product.getStoreId() == null) throw new AccessDeniedException("Product has no store");
        if (UserScopeContextHolder.isPresent()) {
            var scope = UserScopeContextHolder.require();
            if ((scope.getActiveStoreId() != null && !scope.getActiveStoreId().equals(product.getStoreId()))
                    || (scope.getActiveBusinessId() != null && !scope.getActiveBusinessId().equals(product.getBusinessId()))) {
                throw new AccessDeniedException("Product belongs to a different workspace");
            }
        }
        return product;
    }
}
