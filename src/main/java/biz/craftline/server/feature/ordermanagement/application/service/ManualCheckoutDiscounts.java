package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.couponmanagement.application.service.PromotionApplyResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class ManualCheckoutDiscounts {
    public static final String PERMISSION = "order.discount";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private ManualCheckoutDiscounts() {}

    public record Claim(String type, Double value) {
        public boolean supplied() {
            return type != null || value != null;
        }

        public String snapshotType() {
            return "MANUAL_" + type.toUpperCase(java.util.Locale.ROOT);
        }
    }

    public record Result(BigDecimal subtotal, List<BigDecimal> lineDiscounts, BigDecimal billDiscount,
                         List<BigDecimal> manualLines, BigDecimal manualBill,
                         List<BigDecimal> gstDiscounts, BigDecimal totalDiscount, BigDecimal payable) {}

    public static boolean supplied(List<Claim> lines, Claim bill) {
        return bill.supplied() || lines.stream().anyMatch(Claim::supplied);
    }

    public static Result calculate(List<BigDecimal> grossAmounts, PromotionApplyResult promotion,
                                   List<Claim> lineClaims, Claim billClaim) {
        List<BigDecimal> gross = grossAmounts.stream().map(ManualCheckoutDiscounts::money).toList();
        List<BigDecimal> promoLines = new ArrayList<>();
        List<BigDecimal> net = new ArrayList<>();
        for (int i = 0; i < gross.size(); i++) {
            BigDecimal promoLine = money(promotion.getLineDiscounts().get(i)).min(gross.get(i));
            promoLines.add(promoLine);
            net.add(gross.get(i).subtract(promoLine));
        }
        BigDecimal promoBill = money(promotion.getBillDiscount()).min(sum(net));
        List<BigDecimal> promoShares = allocate(net, promoBill);
        List<BigDecimal> manualLines = new ArrayList<>();
        List<BigDecimal> totalLines = new ArrayList<>();
        for (int i = 0; i < net.size(); i++) {
            BigDecimal remaining = net.get(i).subtract(promoShares.get(i));
            BigDecimal manual = amount(lineClaims.get(i), remaining);
            manualLines.add(manual);
            totalLines.add(promoLines.get(i).add(manual));
            net.set(i, remaining.subtract(manual));
        }
        BigDecimal manualBill = amount(billClaim, sum(net));
        List<BigDecimal> manualShares = allocate(net, manualBill);
        List<BigDecimal> gstDiscounts = new ArrayList<>();
        for (int i = 0; i < net.size(); i++) {
            gstDiscounts.add(totalLines.get(i).add(promoShares.get(i)).add(manualShares.get(i)));
        }
        BigDecimal subtotal = sum(gross);
        BigDecimal totalBill = promoBill.add(manualBill);
        BigDecimal totalDiscount = sum(totalLines).add(totalBill);
        return new Result(subtotal, List.copyOf(totalLines), totalBill, List.copyOf(manualLines),
                manualBill, List.copyOf(gstDiscounts), totalDiscount, subtotal.subtract(totalDiscount));
    }

    public static CheckoutGst.Result calculateGst(List<CheckoutGst.Line> lines, Result discounts) {
        var rounded = lines.stream().map(line -> new CheckoutGst.Line(money(line.gross()), line.rate(),
                line.mode(), line.cgst(), line.sgst())).toList();
        return CheckoutGst.calculate(rounded, discounts.gstDiscounts(), ZERO);
    }

    private static BigDecimal amount(Claim claim, BigDecimal remaining) {
        if (!claim.supplied()) return ZERO;
        if (claim.type() == null || claim.value() == null || !Double.isFinite(claim.value()) || claim.value() < 0) {
            throw new IllegalArgumentException("Enter a valid manual discount amount and type");
        }
        BigDecimal value = BigDecimal.valueOf(claim.value());
        BigDecimal discount = switch (claim.type().toLowerCase(java.util.Locale.ROOT)) {
            case "percentage" -> {
                if (value.compareTo(HUNDRED) > 0) {
                    throw new IllegalArgumentException("Manual percentage discount cannot exceed 100%");
                }
                yield remaining.multiply(value).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            }
            case "fixed" -> money(value);
            default -> throw new IllegalArgumentException("Invalid manual discount type");
        };
        if (discount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Manual discount cannot exceed the amount remaining after promotions");
        }
        return discount;
    }

    private static List<BigDecimal> allocate(List<BigDecimal> bases, BigDecimal discount) {
        BigDecimal total = sum(bases);
        BigDecimal running = ZERO;
        BigDecimal allocated = ZERO;
        List<BigDecimal> shares = new ArrayList<>();
        for (BigDecimal base : bases) {
            running = running.add(base);
            BigDecimal cumulative = total.signum() == 0 ? ZERO
                    : discount.multiply(running).divide(total, 2, RoundingMode.HALF_UP);
            shares.add(cumulative.subtract(allocated));
            allocated = cumulative;
        }
        return shares;
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount == null ? ZERO : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(ZERO, BigDecimal::add);
    }
}
