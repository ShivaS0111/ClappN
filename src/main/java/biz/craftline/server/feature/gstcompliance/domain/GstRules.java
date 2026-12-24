package biz.craftline.server.feature.gstcompliance.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

public final class GstRules {
    public static final String REGULAR = "REGULAR";
    public static final String COMPOSITION = "COMPOSITION";
    public static final String UNREGISTERED = "UNREGISTERED";
    public static final String TAXABLE = "TAXABLE";
    public static final String EXEMPT = "EXEMPT";
    public static final String NIL = "NIL";
    public static final String NON_GST = "NON_GST";
    public static final String TAX_INVOICE = "TAX_INVOICE";
    public static final String BILL_OF_SUPPLY = "BILL_OF_SUPPLY";
    public static final String INTRA = "INTRA";
    public static final String INTER = "INTER";

    private static final Pattern GSTIN = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
    private static final Pattern STATE = Pattern.compile("^[0-9]{2}$");
    private static final Pattern HSN = Pattern.compile("^[0-9]{4,8}$");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private GstRules() {}

    public static String normalizeTaxpayerType(String value) {
        if (value == null || value.isBlank()) return null;
        String type = value.trim().toUpperCase(Locale.ROOT);
        if (!REGULAR.equals(type) && !COMPOSITION.equals(type) && !UNREGISTERED.equals(type)) {
            throw new IllegalArgumentException("Taxpayer type must be REGULAR, COMPOSITION or UNREGISTERED");
        }
        return type;
    }

    public static String normalizeClassification(String value) {
        if (value == null || value.isBlank()) return TAXABLE;
        String type = value.trim().toUpperCase(Locale.ROOT);
        if (!TAXABLE.equals(type) && !EXEMPT.equals(type) && !NIL.equals(type) && !NON_GST.equals(type)) {
            throw new IllegalArgumentException("Tax classification must be TAXABLE, EXEMPT, NIL or NON_GST");
        }
        return type;
    }

    public static String normalizeState(String value) {
        if (value == null || value.isBlank()) return null;
        String state = value.trim();
        if (!STATE.matcher(state).matches()) {
            throw new IllegalArgumentException("GST state code must be two digits");
        }
        return state;
    }

    public static String normalizeGstin(String value) {
        if (value == null || value.isBlank()) return null;
        String gstin = value.trim().toUpperCase(Locale.ROOT);
        if (!GSTIN.matcher(gstin).matches()) {
            throw new IllegalArgumentException("Enter a valid 15-character GSTIN");
        }
        return gstin;
    }

    public static String normalizeHsn(String value) {
        if (value == null || value.isBlank()) return null;
        String code = value.trim();
        if (!HSN.matcher(code).matches()) {
            throw new IllegalArgumentException("HSN or SAC must be 4 to 8 digits");
        }
        return code;
    }

    public static boolean canChargeGst(String taxpayerType) {
        return taxpayerType == null || REGULAR.equals(taxpayerType);
    }

    public static String invoiceKind(String taxpayerType) {
        if (COMPOSITION.equals(taxpayerType) || UNREGISTERED.equals(taxpayerType)) {
            return BILL_OF_SUPPLY;
        }
        return TAX_INVOICE;
    }

    public static String supplyType(String sellerState, String placeOfSupply) {
        if (sellerState == null || placeOfSupply == null) return null;
        return sellerState.equals(placeOfSupply) ? INTRA : INTER;
    }

    public static boolean taxableSupply(String classification) {
        String type = classification == null ? TAXABLE : classification;
        return TAXABLE.equals(type);
    }

    public static boolean tcsApplies(boolean tcsEnabled, boolean collectsConsideration, String taxpayerType,
                                    String classification, boolean goods, String supplyType) {
        if (!tcsEnabled || !collectsConsideration || !taxableSupply(classification)) return false;
        if (UNREGISTERED.equals(taxpayerType) || taxpayerType == null) return false;
        if (COMPOSITION.equals(taxpayerType)) {
            return goods && INTRA.equals(supplyType);
        }
        return REGULAR.equals(taxpayerType);
    }

    public static BigDecimal taxableValue(BigDecimal net, BigDecimal gstAmount, String gstMode) {
        BigDecimal base = net == null ? BigDecimal.ZERO : net.max(BigDecimal.ZERO);
        if ("INCLUDED".equals(gstMode) && gstAmount != null) {
            return base.subtract(gstAmount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        }
        return base.setScale(2, RoundingMode.HALF_UP);
    }

    public static TcsSplit tcs(BigDecimal taxableValue, BigDecimal ratePercent, String supplyType) {
        BigDecimal value = taxableValue == null ? BigDecimal.ZERO : taxableValue.max(BigDecimal.ZERO);
        BigDecimal rate = ratePercent == null ? BigDecimal.ONE : ratePercent;
        BigDecimal amount = value.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        if (INTER.equals(supplyType)) {
            return new TcsSplit(amount, BigDecimal.ZERO, BigDecimal.ZERO, amount);
        }
        BigDecimal half = amount.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        return new TcsSplit(amount, half, amount.subtract(half), BigDecimal.ZERO);
    }

    public record AdjustedGst(String mode, Double rate, Double cgst, Double sgst) {}

    public static AdjustedGst applySupplyTax(String taxpayerType, String classification, String supplyType,
                                            String mode, Double rate, Double cgst, Double sgst) {
        if (!canChargeGst(taxpayerType) || !taxableSupply(classification)) {
            return new AdjustedGst("NONE", 0.0, null, null);
        }
        String gstMode = mode == null ? "NONE" : mode;
        if ("NONE".equals(gstMode) || supplyType == null) {
            return new AdjustedGst(gstMode, rate, cgst, sgst);
        }
        double combined = cgst != null || sgst != null
                ? (cgst == null ? 0 : cgst) + (sgst == null ? 0 : sgst)
                : (rate == null ? 0 : rate);
        if (INTER.equals(supplyType)) {
            return new AdjustedGst(gstMode, combined, null, null);
        }
        double half = combined / 2.0;
        return new AdjustedGst(gstMode, combined, half, half);
    }

    public record TcsSplit(BigDecimal amount, BigDecimal cgst, BigDecimal sgst, BigDecimal igst) {}
}
