package biz.craftline.server.feature.businesstype.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServiceCoverageTest {
    private static ServiceCoverage.Search at(String city, String area) {
        return new ServiceCoverage.Search(city, area, null, null, null);
    }

    @Test
    void cityCoverageMatchesIgnoringCaseAndSpacing() {
        var coverage = ServiceCoverage.normalize(new ServiceCoverage("city", " Hyderabad ", null, null, null, null), false);
        assertTrue(coverage.covers(at("hyderabad", null)));
        assertFalse(coverage.covers(at("Chennai", null)));
        assertFalse(coverage.covers(null));
    }

    @Test
    void areaCoverageMatchesListedAreasWithinTheCity() {
        var coverage = ServiceCoverage.normalize(new ServiceCoverage("AREA", "Hyderabad",
                List.of("Banjara Hills", "500081", "banjara  hills"), null, null, null), false);
        assertEquals(List.of("Banjara Hills", "500081"), coverage.areas());
        assertTrue(coverage.covers(at("Hyderabad", "500081")));
        assertFalse(coverage.covers(at("Hyderabad", "Kukatpally")));
        assertFalse(coverage.covers(at("Chennai", "500081")));
    }

    @Test
    void distanceCoverageRespectsServiceRadiusAndCustomerLimit() {
        var coverage = ServiceCoverage.normalize(new ServiceCoverage("DISTANCE", null, null, 10.0, 17.4435, 78.3772), false);
        var near = new ServiceCoverage.Search(null, null, 17.4483, 78.3915, null);
        assertTrue(coverage.covers(near));
        assertFalse(coverage.covers(new ServiceCoverage.Search(null, null, 17.4483, 78.3915, 1.0)));
        assertFalse(coverage.covers(new ServiceCoverage.Search(null, null, 13.0827, 80.2707, null)));
        assertFalse(coverage.covers(at("Hyderabad", null)));
    }

    @Test
    void linkedCoverageIsNotDiscoverableAndStoreOverridesCatalog() {
        var linked = ServiceCoverage.normalize(new ServiceCoverage("LINKED", null, null, null, null, null), false);
        var city = ServiceCoverage.normalize(new ServiceCoverage("CITY", "Hyderabad", null, null, null, null), false);
        assertFalse(linked.discoverable());
        assertSame(city, ServiceCoverage.effective(null, city));
        assertSame(linked, ServiceCoverage.effective(linked, city));
    }

    @Test
    void invalidCoverageIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ServiceCoverage.normalize(
                new ServiceCoverage("CITY", " ", null, null, null, null), false));
        assertThrows(IllegalArgumentException.class, () -> ServiceCoverage.normalize(
                new ServiceCoverage("AREA", null, List.of(" "), null, null, null), false));
        assertThrows(IllegalArgumentException.class, () -> ServiceCoverage.normalize(
                new ServiceCoverage("DISTANCE", null, null, 5.0, null, null), false));
        assertThrows(IllegalArgumentException.class, () -> ServiceCoverage.normalize(
                new ServiceCoverage("INHERIT", null, null, null, null, null), false));
    }
}
