package biz.craftline.server.feature.couponmanagement.application.service;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Builder
public class PromotionApplyResult {
    private BigDecimal subtotal;
    private BigDecimal totalLineDiscount;
    private BigDecimal billDiscount;
    private String billDiscountType;
    private String couponCode;
    private BigDecimal totalDiscount;
    private BigDecimal payable;
    @Builder.Default
    private List<Long> appliedPromotionIds = new ArrayList<>();
    /** Parallel to context lines — discount per line after apply. */
    @Builder.Default
    private List<BigDecimal> lineDiscounts = new ArrayList<>();

    @Builder.Default
    private List<Contribution> contributions = new ArrayList<>();

    public record Contribution(Long promotionId, List<BigDecimal> lineDiscounts, BigDecimal billDiscount) { }

    /**
     * Attribute the accepted line and bill discounts in promotion application order.
     * A lower accepted discount consumes only the corresponding entitlement.
     */
    public Map<Long, BigDecimal> attributeDiscounts(List<BigDecimal> acceptedLines, BigDecimal acceptedBill) {
        List<BigDecimal> remaining = new ArrayList<>(acceptedLines);
        BigDecimal billRemaining = acceptedBill;
        Map<Long, BigDecimal> attributed = new LinkedHashMap<>();
        for (Contribution contribution : contributions) {
            BigDecimal amount = contribution.billDiscount().min(billRemaining);
            billRemaining = billRemaining.subtract(amount);
            for (int i = 0; i < remaining.size(); i++) {
                BigDecimal lineAmount = contribution.lineDiscounts().get(i).min(remaining.get(i));
                remaining.set(i, remaining.get(i).subtract(lineAmount));
                amount = amount.add(lineAmount);
            }
            if (amount.signum() > 0) {
                attributed.put(contribution.promotionId(), amount);
            }
        }
        if (billRemaining.signum() != 0 || remaining.stream().anyMatch(amount -> amount.signum() != 0)) {
            throw new IllegalArgumentException("Accepted discounts exceed the corresponding promotion entitlements");
        }
        return attributed;
    }
}
