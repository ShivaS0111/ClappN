package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.capability.Capability;
import biz.craftline.server.feature.capability.CapabilityEngine;
import biz.craftline.server.feature.ordermanagement.domain.model.Order;
import biz.craftline.server.util.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * Optional prescription ID and file on an order. Both stay optional when the store enables upload.
 */
@Service
@RequiredArgsConstructor
public class OrderPrescription {
    private final CapabilityEngine capabilities;
    private final FileStorageService files;

    public boolean enabled(Long storeId) {
        return capabilities.store(storeId).enabled(Capability.PRESCRIPTION_UPLOAD);
    }

    public void apply(Order request) {
        String id = text(request.getPrescriptionId());
        String file = text(request.getPrescriptionFileUrl());
        if (id != null && id.length() > 80) {
            throw new IllegalArgumentException("Prescription ID must be 80 characters or fewer");
        }
        boolean supplied = id != null || file != null;
        if (!enabled(request.getStoreId())) {
            if (supplied) throw new IllegalArgumentException("Prescription upload is disabled for this store");
            request.setPrescriptionId(null);
            request.setPrescriptionFileUrl(null);
            return;
        }
        if (file != null && !files.storedPrescription(file)) {
            throw new IllegalArgumentException("Upload the prescription file before placing the order");
        }
        request.setPrescriptionId(id);
        request.setPrescriptionFileUrl(file);
    }

    public String store(Long storeId, MultipartFile file) throws IOException {
        if (!enabled(storeId)) throw new IllegalArgumentException("Prescription upload is disabled for this store");
        return files.storePrescription(file);
    }

    private static String text(String value) {
        if (value == null) return null;
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
