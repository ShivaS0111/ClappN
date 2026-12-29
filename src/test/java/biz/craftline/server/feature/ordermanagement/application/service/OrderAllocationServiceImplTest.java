package biz.craftline.server.feature.ordermanagement.application.service;

import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.inventorymanagement.infra.repository.ProductLotRepository;
import biz.craftline.server.feature.ordermanagement.infra.repository.OrderAllocatedLotRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderAllocationServiceImplTest {
    @Mock ProductLotService productLotService;
    @Mock ProductLotRepository lotRepository;
    @Mock OrderAllocatedLotRepository allocatedLotRepository;
    @InjectMocks OrderAllocationServiceImpl allocation;

    @Test
    void skipsInventoryWhenTheOfferingHasNoLots() {
        when(lotRepository.existsByProductId(50L)).thenReturn(false);

        assertTrue(allocation.allocate(1L, 50L, 2, 100L).isEmpty());
        verify(productLotService, never()).findAvailableLotsForAllocation(1L, 50L);
    }

    @Test
    void requiresStockWhenTheOfferingUsesLots() {
        when(lotRepository.existsByProductId(50L)).thenReturn(true);
        when(productLotService.findAvailableLotsForAllocation(1L, 50L)).thenReturn(List.of());

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class,
                () -> allocation.allocate(1L, 50L, 1, 100L));
    }
}
