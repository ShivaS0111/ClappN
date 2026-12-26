package biz.craftline.server.feature.businessstore;

import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoreCurrencyTest {
    @Test void countryDeterminesCurrency() {
        assertEquals("INR", StoreCurrency.code(null));
        assertEquals("INR", StoreCurrency.code("IN"));
        assertEquals("USD", StoreCurrency.code("US"));
        assertEquals("EUR", StoreCurrency.code("DE"));
        assertEquals("AED", StoreCurrency.code("AE"));
        assertThrows(IllegalArgumentException.class, () -> StoreCurrency.code("ZZ"));
        assertThrows(IllegalArgumentException.class, () -> StoreCurrency.code("KW"));
    }
}
