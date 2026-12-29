package biz.craftline.server.feature.ordermanagement.application.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeliveryRulesTest {
    @Test
    void emptyAreasAcceptAnyAddressAndListedAreasMustAppearInTheAddress() {
        DeliveryRules.requireArea("12 Main Street", List.of());
        DeliveryRules.requireArea("Flat 2, Banjara Hills, Hyderabad", List.of("Banjara Hills", "500034"));
        assertThrows(IllegalArgumentException.class,
                () -> DeliveryRules.requireArea("12 Main Street", List.of("Banjara Hills")));
    }

    @Test
    void feeAndAreasAreNormalizedWithoutInventingACharge() {
        assertEquals(new BigDecimal("0.00"), DeliveryRules.normalizeFee(null));
        assertEquals(new BigDecimal("25.50"), DeliveryRules.normalizeFee(new BigDecimal("25.5")));
        assertThrows(IllegalArgumentException.class, () -> DeliveryRules.normalizeFee(new BigDecimal("-1")));
        assertEquals(List.of("Banjara Hills", "500034"),
                DeliveryRules.normalizeAreas(List.of(" Banjara  Hills ", "banjara hills", "500034", "")));
    }
}
