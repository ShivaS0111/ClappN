package biz.craftline.server.feature.inventorymanagement.application.service;

import biz.craftline.server.feature.inventorymanagement.api.dto.LotSaleLineDTO;
import biz.craftline.server.feature.inventorymanagement.api.dto.LotSalesSummaryDTO;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderItemStatus;
import biz.craftline.server.feature.ordermanagement.application.enums.OrderStatus;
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

    @Transactional(readOnly = true)
    public LotSalesSummaryDTO summarize(Long lotId) {
        lotService.getLotById(lotId);
        Map<SalePrice, SaleBucket> salesByPrice = new LinkedHashMap<>();
        for (OrderAllocatedLotEntity allocation : allocatedLotRepository.findByProductLotId(lotId)) {
            OrderItemEntity item = orderItemRepository.findById(allocation.getOrderItemId()).orElse(null);
            if (item == null || item.getOrder() == null) {
                continue;
            }
            if (!OrderStatus.COMPLETED.name().equals(item.getOrder().getStatus())) {
                continue;
            }
            if (item.getStatus() == OrderItemStatus.CANCELLED || item.getStatus() == OrderItemStatus.RETURNED) {
                continue;
            }
            int allocated = allocation.getAllocatedQuantity();
            String code = item.getOrder().getCurrencyCode();
            SalePrice key = new SalePrice(code == null ? "INR" : code, item.getPrice());
            SaleBucket bucket = salesByPrice.computeIfAbsent(key, price -> new SaleBucket());
            bucket.quantity += allocated;
            bucket.discount += allocatedDiscount(item, allocated);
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

    static double allocatedDiscount(OrderItemEntity item, int allocatedQuantity) {
        double lineDiscount = item.getDiscountAmount() == null ? 0 : item.getDiscountAmount();
        double billShare = item.getBillDiscountShare() == null ? 0 : item.getBillDiscountShare().doubleValue();
        double itemDiscount = lineDiscount + billShare;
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
