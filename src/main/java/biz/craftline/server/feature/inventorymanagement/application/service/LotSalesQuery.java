package biz.craftline.server.feature.inventorymanagement.application.service;

import biz.craftline.server.feature.businessstore.application.service.PackagePricingService;
import biz.craftline.server.feature.inventorymanagement.api.dto.LotSaleLineDTO;
import biz.craftline.server.feature.inventorymanagement.api.dto.LotSalesSummaryDTO;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLot;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.ordermanagement.application.enums.LifecycleStatuses;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderItemStatus;
import biz.craftline.server.feature.ordermanagement.application.service.PackageContentsJson;
import biz.craftline.server.feature.ordermanagement.domain.model.PackageContent;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderItemEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class LotSalesQuery {

    private final ProductLotService lotService;
    private final OrderAllocatedLotRepository allocatedLotRepository;
    private final OrderItemRepository orderItemRepository;
    private final PackagePricingService packagePricingService;

    @Transactional(readOnly = true)
    public LotSalesSummaryDTO summarize(Long lotId) {
        ProductLot lot = lotService.getLotById(lotId);
        Map<SalePrice, SaleBucket> salesByPrice = new LinkedHashMap<>();
        for (OrderAllocatedLotEntity allocation : allocatedLotRepository.findByProductLotId(lotId)) {
            OrderItemEntity item = orderItemRepository.findById(allocation.getOrderItemId()).orElse(null);
            if (item == null || item.getOrder() == null) {
                continue;
            }
            if (!LifecycleStatuses.isSettledSale(item.getOrder().getStatus(), item.getOrder().isCustomerPickup())) {
                continue;
            }
            if (item.getStatus() == OrderItemStatus.CANCELLED || item.getStatus() == OrderItemStatus.RETURNED) {
                continue;
            }
            int allocated = allocation.getAllocatedQuantity();
            String code = item.getOrder().getCurrencyCode();
            double unitPrice = item.getPrice();
            double discount = allocatedDiscount(item, allocated);
            if (item.getItemType() != null && item.getItemType() == 4L) {
                double share = packageUnitShare(item, allocation.getOrderItemId(), lot);
                unitPrice = roundMoney(item.getPrice() * share);
                int packages = Math.max(1, item.getQuantity());
                discount = roundMoney(itemDiscount(item) * share * allocated / packages);
            }
            SalePrice key = new SalePrice(code == null ? "INR" : code, unitPrice);
            SaleBucket bucket = salesByPrice.computeIfAbsent(key, price -> new SaleBucket());
            bucket.quantity += allocated;
            bucket.discount += discount;
        }
        List<LotSaleLineDTO> lines = new ArrayList<>();
        Map<String, Double> totals = new LinkedHashMap<>();
        for (Map.Entry<SalePrice, SaleBucket> entry : salesByPrice.entrySet()) {
            double discount = roundMoney(entry.getValue().discount);
            double amount = roundMoney(entry.getKey().unitPrice() * entry.getValue().quantity - discount);
            totals.merge(entry.getKey().currency(), amount, (a, b) -> roundMoney(a + b));
            lines.add(LotSaleLineDTO.builder()
                    .quantity(entry.getValue().quantity)
                    .currencyCode(entry.getKey().currency())
                    .unitPrice(entry.getKey().unitPrice())
                    .discount(discount)
                    .amount(amount)
                    .build());
        }
        lines.sort(Comparator.comparing(LotSaleLineDTO::getUnitPrice).reversed());
        Double total = totals.size() > 1 ? null : totals.values().stream().findFirst().orElse(0.0);
        return LotSalesSummaryDTO.builder().total(total).totalsByCurrency(totals).lines(lines).build();
    }

    /** Fraction of one package's price earned by a single unit of this lot's product. */
    private double packageUnitShare(OrderItemEntity item, Long orderItemId, ProductLot lot) {
        Long storeId = item.getOrder().getStoreId();
        List<PackageContent> contents = PackageContentsJson.read(item.getPackageContents());
        if (contents.isEmpty()) {
            contents = packagePricingService.currentContents(storeId, item.getItemId());
        }
        Long productId = lot == null ? null : lot.getProductId();
        PackageContent own = contents.stream()
                .filter(content -> "PRODUCT".equals(content.getItemType()) && productId != null
                        && productId.equals(content.getItemId()))
                .findFirst().orElse(null);
        if (own == null) {
            int units = allocatedLotRepository.findByOrderItemId(orderItemId).stream()
                    .mapToInt(OrderAllocatedLotEntity::getAllocatedQuantity).sum();
            int packages = Math.max(1, item.getQuantity());
            return units <= 0 ? 0 : (double) packages / units;
        }
        boolean snapshotted = contents.stream().allMatch(content -> content.getUnitPrice() != null);
        double total = 0;
        double ownPrice = 0;
        int totalUnits = 0;
        for (PackageContent content : contents) {
            int quantity = content.getQuantity() == null ? 1 : Math.max(1, content.getQuantity());
            double price = snapshotted ? content.getUnitPrice()
                    : packagePricingService.currentSellingPrice(storeId, content.getItemType(), content.getItemId());
            price = Math.max(0, price);
            total += price * quantity;
            totalUnits += quantity;
            if (content == own) ownPrice = price;
        }
        return total > 0 ? ownPrice / total : 1.0 / totalUnits;
    }

    private static double itemDiscount(OrderItemEntity item) {
        double lineDiscount = item.getDiscountAmount() == null ? 0 : item.getDiscountAmount();
        double billShare = item.getBillDiscountShare() == null ? 0 : item.getBillDiscountShare().doubleValue();
        return lineDiscount + billShare;
    }

    static double allocatedDiscount(OrderItemEntity item, int allocatedQuantity) {
        double itemDiscount = itemDiscount(item);
        int itemQuantity = item.getQuantity() > 0 ? item.getQuantity() : allocatedQuantity;
        if (itemQuantity <= 0 || allocatedQuantity <= 0 || itemDiscount == 0) {
            return 0;
        }
        return roundMoney(itemDiscount * allocatedQuantity / itemQuantity);
    }

    private static double roundMoney(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record SalePrice(String currency, double unitPrice) {}

    private static final class SaleBucket {
        private int quantity;
        private double discount;
    }
}
