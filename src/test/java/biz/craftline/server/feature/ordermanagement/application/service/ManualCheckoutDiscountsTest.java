package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.couponmanagement.application.service.PromotionApplyResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ManualCheckoutDiscountsTest {
    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    @Test
    void manualDiscountsRoundAfterPromotionAndBeforeMixedGst() {
        var promotion = PromotionApplyResult.builder()
                .lineDiscounts(List.of(money("115.00"), money("0.00")))
                .billDiscount(money("25.00")).build();
        var result = ManualCheckoutDiscounts.calculate(List.of(money("1150.00"), money("299.00")),
                promotion, List.of(new ManualCheckoutDiscounts.Claim("percentage", 6.25),
                        new ManualCheckoutDiscounts.Claim("fixed", 10.01)),
                new ManualCheckoutDiscounts.Claim("fixed", 17.13));
        assertEquals(List.of(money("63.48"), money("10.01")), result.manualLines());
        assertEquals(List.of(money("178.48"), money("10.01")), result.lineDiscounts());
        assertEquals(money("42.13"), result.billDiscount());
        assertEquals(money("230.62"), result.totalDiscount());
        var gst = ManualCheckoutDiscounts.calculateGst(List.of(
                new CheckoutGst.Line(money("1150.00"), 5.0, "INCLUDED", null, null),
                new CheckoutGst.Line(money("299.00"), 18.0, "EXTRA", null, null)), result);
        assertEquals(List.of(money("44.71"), money("50.30")), gst.lineAmounts());
        assertEquals(money("1268.68"), result.payable().add(gst.extra()));
    }

    @Test
    void rejectsExcessiveAndInvalidManualDiscounts() {
        var promotion = PromotionApplyResult.builder().lineDiscounts(List.of(money("10.00")))
                .billDiscount(money("20.00")).build();
        var gross = List.of(money("100.00"));
        var none = new ManualCheckoutDiscounts.Claim(null, null);
        assertThrows(IllegalArgumentException.class, () -> ManualCheckoutDiscounts.calculate(gross,
                promotion, List.of(new ManualCheckoutDiscounts.Claim("fixed", 70.01)), none));
        assertThrows(IllegalArgumentException.class, () -> ManualCheckoutDiscounts.calculate(gross,
                promotion, List.of(none), new ManualCheckoutDiscounts.Claim("percentage", 101.0)));
        assertThrows(IllegalArgumentException.class, () -> ManualCheckoutDiscounts.calculate(gross,
                promotion, List.of(none), new ManualCheckoutDiscounts.Claim("fixed", -1.0)));
    }
}
