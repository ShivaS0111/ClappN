package biz.craftline.server.feature.ordermanagement.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class CheckoutGst {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private CheckoutGst() {}

    public record Line(BigDecimal gross, Double rate, String mode, Double cgst, Double sgst) {}
    public record Result(List<BigDecimal> lineAmounts, List<BigDecimal> billShares, BigDecimal total, BigDecimal extra) {}

    public static Result calculate(List<Line> lines, List<BigDecimal> discounts, BigDecimal billDiscount) {
        var net = new ArrayList<BigDecimal>();
        for (int i = 0; i < lines.size(); i++) {
            net.add(lines.get(i).gross().subtract(i < discounts.size() ? discounts.get(i) : BigDecimal.ZERO).max(BigDecimal.ZERO));
        }
        BigDecimal netTotal = net.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal bill = (billDiscount == null ? BigDecimal.ZERO : billDiscount).min(netTotal).max(BigDecimal.ZERO);
        BigDecimal cumulativeNet = BigDecimal.ZERO;
        List<BigDecimal> shares = new java.util.ArrayList<>();
        BigDecimal allocated = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal extra = BigDecimal.ZERO;
        var amounts = new ArrayList<BigDecimal>();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            cumulativeNet = cumulativeNet.add(net.get(i));
            BigDecimal cumulativeShare = netTotal.signum() == 0 ? BigDecimal.ZERO
                    : bill.multiply(cumulativeNet).divide(netTotal, 2, RoundingMode.HALF_UP);
            BigDecimal share = cumulativeShare.subtract(allocated);
            shares.add(share);
            BigDecimal base = net.get(i).subtract(share).max(BigDecimal.ZERO);
            allocated = cumulativeShare;
            String mode = line.mode() == null ? "NONE" : line.mode();
            if (!List.of("NONE", "EXTRA", "INCLUDED").contains(mode)) {
                throw new IllegalArgumentException("Invalid line GST mode");
            }
            BigDecimal amount = BigDecimal.ZERO;
            if (!mode.equals("NONE")) {
                boolean split = line.cgst() != null || line.sgst() != null;
                BigDecimal central = split ? rate(line.cgst()) : rate(line.rate());
                BigDecimal state = split ? rate(line.sgst()) : BigDecimal.ZERO;
                BigDecimal combined = central.add(state);
                if (combined.signum() <= 0 || combined.compareTo(HUNDRED) > 0) {
                    throw new IllegalArgumentException("Enter a positive GST rate up to 100%");
                }
                BigDecimal divisor = mode.equals("INCLUDED") ? HUNDRED.add(combined) : HUNDRED;
                amount = base.multiply(central).divide(divisor, 2, RoundingMode.HALF_UP)
                        .add(base.multiply(state).divide(divisor, 2, RoundingMode.HALF_UP));
            }
            amounts.add(amount);
            total = total.add(amount);
            if (mode.equals("EXTRA")) extra = extra.add(amount);
        }
        return new Result(List.copyOf(amounts), List.copyOf(shares), total, extra);
    }
    private static BigDecimal rate(Double value) {
        if (value == null || !Double.isFinite(value) || value < 0 || value > 100) {
            throw new IllegalArgumentException("Invalid line GST rate");
        }
        return BigDecimal.valueOf(value);
    }
}
