package biz.craftline.server.feature.businesstype.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CatalogSearchNamesTest {
    @Test
    void cleansBlankDuplicateAndKeepsTheFirstSpelling() {
        assertEquals(List.of("Hair cut", "हेयरकट"), CatalogSearchNames.clean(List.of(" Hair   cut ", "hair cut", "हेयरकट", " ")));
        assertNull(CatalogSearchNames.clean(null));
        assertEquals(List.of(), CatalogSearchNames.clean(List.of()));
    }

    @Test
    void rejectsTooManyOrTooLongNames() {
        assertThrows(IllegalArgumentException.class, () -> CatalogSearchNames.clean(List.of("x".repeat(81))));
        assertThrows(IllegalArgumentException.class, () -> CatalogSearchNames.clean(
                java.util.stream.IntStream.rangeClosed(1, 21).mapToObj(i -> "name" + i).toList()));
    }

    @Test
    void matchesEveryWordAcrossScriptsAndPunctuation() {
        assertTrue(CatalogSearchNames.matches("hair cut", "Hair-Cut", "Salon"));
        assertTrue(CatalogSearchNames.matches("हेयरकट", "Haircut", "हेयरकट"));
        assertTrue(CatalogSearchNames.matches("spa hair", "Hair spa treatment"));
        assertFalse(CatalogSearchNames.matches("bridal", "Haircut", "हेयरकट"));
        assertTrue(CatalogSearchNames.matches("  ", "Haircut"));
    }
}
