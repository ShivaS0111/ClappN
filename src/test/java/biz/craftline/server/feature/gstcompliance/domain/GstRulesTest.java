package biz.craftline.server.feature.gstcompliance.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class GstRulesTest {

    @Test
    void compositionAndUnregisteredCannotChargeGst() {
        var composition = GstRules.applySupplyTax("COMPOSITION", "TAXABLE", "INTRA", "EXTRA", 18.0, null, null);
        var unregistered = GstRules.applySupplyTax("UNREGISTERED", "TAXABLE", "INTRA", "INCLUDED", 5.0, 2.5, 2.5);
        assertEquals("NONE", composition.mode());
        assertEquals("NONE", unregistered.mode());
        assertEquals("BILL_OF_SUPPLY", GstRules.invoiceKind("COMPOSITION"));
        assertEquals("TAX_INVOICE", GstRules.invoiceKind("REGULAR"));
        assertEquals("TAX_INVOICE", GstRules.invoiceKind(null));
    }

    @Test
    void placeOfSupplySelectsIgstOrSplitGst() {
        var intra = GstRules.applySupplyTax("REGULAR", "TAXABLE", "INTRA", "EXTRA", 18.0, null, null);
        var inter = GstRules.applySupplyTax("REGULAR", "TAXABLE", "INTER", "INCLUDED", 18.0, 9.0, 9.0);
        assertEquals(9.0, intra.cgst());
        assertEquals(9.0, intra.sgst());
        assertEquals(18.0, inter.rate());
        assertNull(inter.cgst());
        assertEquals("INTRA", GstRules.supplyType("36", "36"));
        assertEquals("INTER", GstRules.supplyType("36", "27"));
    }

    @Test
    void tcsUsesTaxableValueExcludingGstAndSkipsExemptOrSellerCollectedCash() {
        assertEquals(new BigDecimal("100.00"), GstRules.taxableValue(new BigDecimal("118.00"), new BigDecimal("18.00"), "INCLUDED"));
        assertEquals(new BigDecimal("100.00"), GstRules.taxableValue(new BigDecimal("100.00"), new BigDecimal("18.00"), "EXTRA"));
        assertFalse(GstRules.tcsApplies(true, false, "REGULAR", "TAXABLE", true, "INTRA"));
        assertFalse(GstRules.tcsApplies(true, true, "UNREGISTERED", "TAXABLE", true, "INTRA"));
        assertFalse(GstRules.tcsApplies(true, true, "REGULAR", "EXEMPT", true, "INTRA"));
        assertTrue(GstRules.tcsApplies(true, true, "REGULAR", "TAXABLE", true, "INTRA"));
        assertTrue(GstRules.tcsApplies(true, true, "COMPOSITION", "TAXABLE", true, "INTRA"));
        assertFalse(GstRules.tcsApplies(true, true, "COMPOSITION", "TAXABLE", false, "INTRA"));
        var intra = GstRules.tcs(new BigDecimal("100.00"), new BigDecimal("1.0000"), "INTRA");
        var inter = GstRules.tcs(new BigDecimal("100.00"), new BigDecimal("1.0000"), "INTER");
        assertEquals(new BigDecimal("1.00"), intra.amount());
        assertEquals(new BigDecimal("0.50"), intra.cgst());
        assertEquals(new BigDecimal("0.50"), intra.sgst());
        assertEquals(new BigDecimal("1.00"), inter.igst());
    }

    @Test
    void rejectsInvalidGstinAndHsn() {
        assertEquals("36AABCU9603R1ZM", GstRules.normalizeGstin("36aabcu9603r1zm"));
        assertThrows(IllegalArgumentException.class, () -> GstRules.normalizeGstin("BAD"));
        assertEquals("7117", GstRules.normalizeHsn("7117"));
        assertThrows(IllegalArgumentException.class, () -> GstRules.normalizeHsn("HSN"));
    }
}
