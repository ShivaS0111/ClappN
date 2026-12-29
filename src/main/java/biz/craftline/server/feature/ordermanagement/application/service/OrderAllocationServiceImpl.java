package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLot;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderAllocatedLot;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderAllocatedLotEntity;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@AllArgsConstructor
@Service
public class OrderAllocationServiceImpl {

    private final ProductLotService productLotService;
    private final ProductLotRepository lotRepository;
    private final OrderAllocatedLotRepository allocatedLotRepository;

    /**
     * FEFO allocation: allocate across lots by expiry ASC (partial allowed).
     * An offering with no lots sells from the stored store price and skips inventory.
     */
    @Transactional
    public List<OrderAllocatedLot> allocate(Long storeId, Long productId, int quantity, Long orderItemId) {
        if (!lotRepository.existsByProductId(productId)) {
            return List.of();
        }
        List<ProductLot> lots = productLotService.findAvailableLotsForAllocation(storeId, productId);

        int remaining = quantity;
        List<OrderAllocatedLot> allocations = new ArrayList<>();

        for (var lot : lots) {
            if (remaining <= 0) break;
            int available = lot.getAvailable();
            if (available <= 0) continue;
            int allocate = Math.min(available, remaining);

            // create product lot transaction - BLOCK (delegated to productLotRepository/service)
            productLotService.productLotBlock(lot.getId(), allocate, "ORDER_ALLOC", orderItemId);

            // persist allocation record
            OrderAllocatedLotEntity ent =
                    OrderAllocatedLotEntity.builder()
                            .orderItemId(orderItemId)
                            .productLotId(lot.getId())
                            .allocatedQuantity(allocate)
                            .build();
            allocatedLotRepository.save(ent);

            allocations.add(OrderAllocatedLot.builder()
                    .orderItemId(orderItemId)
                    .productLotId(lot.getId())
                    .allocatedQuantity(allocate)
                    .build());

            remaining -= allocate;
        }

        if (remaining > 0) {
            throw new RuntimeException("Insufficient stock for product " + productId);
        }

        return allocations;
    }
}
