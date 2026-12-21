package biz.craftline.server.feature.ordermanagement.application.service;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CheckoutGstTest {
    @Test
    void mixedPricingAppliesSaleDiscountsAndRule35PerComponent() {
        var result = CheckoutGst.calculate(List.of(
                new CheckoutGst.Line(new BigDecimal("1725"), null, "EXTRA", 9.0, 9.0),
                new CheckoutGst.Line(new BigDecimal("575"), 18.0, "INCLUDED", null, null)),
                List.of(new BigDecimal("172.50"), new BigDecimal("57.50")), new BigDecimal("25"));
        assertEquals(List.of(new BigDecimal("276.08"), new BigDecimal("77.99")), result.lineAmounts());
        assertEquals(List.of(new BigDecimal("18.75"), new BigDecimal("6.25")), result.billShares());
        assertEquals(new BigDecimal("354.07"), result.total());
        assertEquals(new BigDecimal("276.08"), result.extra());
    }
}
