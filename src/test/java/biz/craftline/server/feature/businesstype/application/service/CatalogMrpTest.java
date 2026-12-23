package biz.craftline.server.feature.businesstype.application.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CatalogMrpTest {
    @Test
    void acceptsMissingMrpAndSellingAtOrBelowMrp() {
        assertDoesNotThrow(() -> CatalogMrp.validate(null, 120f));
        assertDoesNotThrow(() -> CatalogMrp.validate(150f, 120f));
        assertDoesNotThrow(() -> CatalogMrp.validate(150f, 150f));
        assertDoesNotThrow(() -> CatalogMrp.validate(150d, null));
    }

    @Test
    void rejectsNegativeMrpAndSellingAboveMrp() {
        assertThrows(IllegalArgumentException.class, () -> CatalogMrp.validate(-1f, 10f));
        assertThrows(IllegalArgumentException.class, () -> CatalogMrp.validate(100f, 120f));
        assertThrows(IllegalArgumentException.class, () -> CatalogMrp.validate(100d, 100.01d));
    }
}
