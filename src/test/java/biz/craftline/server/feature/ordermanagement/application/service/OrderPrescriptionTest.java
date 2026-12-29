package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.capability.Capability;
import biz.craftline.server.feature.capability.CapabilityEngine;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.util.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPrescriptionTest {
    @Mock CapabilityEngine capabilities;
    @Mock CapabilityEngine.Policy policy;
    @Mock FileStorageService files;
    @InjectMocks OrderPrescription prescriptions;

    @Test
    void disabledStoreRejectsPrescriptionDetails() {
        when(capabilities.store(1L)).thenReturn(policy);
        when(policy.enabled(Capability.PRESCRIPTION_UPLOAD)).thenReturn(false);
        Order order = new Order();
        order.setStoreId(1L);
        order.setPrescriptionId("RX-1");
        assertEquals("Prescription upload is disabled for this store",
                assertThrows(IllegalArgumentException.class, () -> prescriptions.apply(order)).getMessage());
    }

    @Test
    void enabledStoreKeepsOptionalPrescription() {
        when(capabilities.store(1L)).thenReturn(policy);
        when(policy.enabled(Capability.PRESCRIPTION_UPLOAD)).thenReturn(true);
        when(files.storedPrescription("/uploads/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.pdf")).thenReturn(true);
        Order order = new Order();
        order.setStoreId(1L);
        order.setPrescriptionId("  RX-1  ");
        order.setPrescriptionFileUrl("/uploads/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.pdf");
        prescriptions.apply(order);
        assertEquals("RX-1", order.getPrescriptionId());
        assertEquals("/uploads/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.pdf", order.getPrescriptionFileUrl());
    }

    @Test
    void enabledStoreAllowsOrderWithoutPrescription() {
        when(capabilities.store(1L)).thenReturn(policy);
        when(policy.enabled(Capability.PRESCRIPTION_UPLOAD)).thenReturn(true);
        Order order = new Order();
        order.setStoreId(1L);
        prescriptions.apply(order);
        assertNull(order.getPrescriptionId());
        assertNull(order.getPrescriptionFileUrl());
    }
}
