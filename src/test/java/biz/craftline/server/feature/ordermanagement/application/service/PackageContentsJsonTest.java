package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.ordermanagement.domain.model.PackageContent;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PackageContentsJsonTest {

    @Test
    void roundTripsPackageProductsAndServices() {
        List<PackageContent> contents = List.of(
                PackageContent.builder().itemType("PRODUCT").itemId(2L).name("Tic-Tac Hair Clips").quantity(2).build(),
                PackageContent.builder().itemType("SERVICE").itemId(6L).name("Alterations").quantity(1).build()
        );
        List<PackageContent> restored = PackageContentsJson.read(PackageContentsJson.write(contents));
        assertEquals(2, restored.size());
        assertEquals("Tic-Tac Hair Clips", restored.get(0).getName());
        assertEquals(2, restored.get(0).getQuantity());
        assertEquals("Alterations", restored.get(1).getName());
        assertEquals("SERVICE", restored.get(1).getItemType());
    }
}
