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
        Map<Double, SaleBucket> salesByPrice = new LinkedHashMap<>();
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
            SaleBucket bucket = salesByPrice.computeIfAbsent(item.getPrice(), price -> new SaleBucket());
            bucket.quantity += allocated;
            bucket.discount += allocatedDiscount(item, allocated);
        }
        List<LotSaleLineDTO> lines = new ArrayList<>();
        double total = 0;
        for (Map.Entry<Double, SaleBucket> entry : salesByPrice.entrySet()) {
            double discount = roundMoney(entry.getValue().discount);
            double amount = roundMoney(entry.getKey() * entry.getValue().quantity - discount);
            total += amount;
            lines.add(LotSaleLineDTO.builder()
                    .quantity(entry.getValue().quantity)
                    .unitPrice(entry.getKey())
                    .discount(discount)
                    .amount(amount)
                    .build());
        }
        lines.sort(Comparator.comparing(LotSaleLineDTO::getUnitPrice).reversed());
        return LotSalesSummaryDTO.builder().total(roundMoney(total)).lines(lines).build();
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

    private static final class SaleBucket {
        private int quantity;
        private double discount;
    }
}
