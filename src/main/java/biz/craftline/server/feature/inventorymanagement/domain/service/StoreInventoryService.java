package biz.craftline.server.feature.inventorymanagement.domain.service;

import biz.craftline.server.feature.inventorymanagement.domain.model.StoreInventory;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public interface StoreInventoryService {
    StoreInventory addStock(Long storeId, Long productId, int quantity, String referenceType,
                            String referenceId, String reason);

    StoreInventory adjustLotQuantity(Long storeId, Long productId, int quantityDelta,
                                     String referenceType, String referenceId, String reason);

    StoreInventory adjustForSale(Long storeId, Long productId, int quantity, String referenceType,
                                       String referenceId, String reason);

    StoreInventory adjustBlocked(Long storeId, Long productId, int blockedDelta, String reason);

    List<StoreInventory> findByStoreId(Long storeId);

    List<StoreInventory> findLowStockByStoreId(Long storeId, int threshold);

    long countLowStockByStoreId(Long storeId, int threshold);

}
