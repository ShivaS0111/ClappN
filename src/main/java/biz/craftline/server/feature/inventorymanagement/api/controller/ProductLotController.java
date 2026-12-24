package biz.craftline.server.feature.inventorymanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.inventorymanagement.api.dto.LotSalesSummaryDTO;
import biz.craftline.server.feature.inventorymanagement.api.dto.ProductLotDTO;
import biz.craftline.server.feature.inventorymanagement.api.dto.ProductLotTransactionDTO;
import biz.craftline.server.feature.inventorymanagement.application.service.LotSalesQuery;
import biz.craftline.server.feature.inventorymanagement.api.mapper.ProductLotDTOMapper;
import biz.craftline.server.feature.inventorymanagement.api.mapper.ProductLotTransactionDTOMapper;
import biz.craftline.server.feature.inventorymanagement.api.request.AddProductLotRequest;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLot;
import biz.craftline.server.feature.inventorymanagement.domain.model.ProductLotTransaction;
import biz.craftline.server.feature.inventorymanagement.domain.service.ProductLotService;
import biz.craftline.server.feature.inventorymanagement.application.enums.TransactionType;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.service.StoreItemPriceService;
import biz.craftline.server.feature.businesstype.application.service.CatalogMrp;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/product-lots")
@RequiredArgsConstructor
public class ProductLotController {

    private final ProductLotService lotService;
    private final LotSalesQuery lotSalesQuery;
    private final StoreItemPriceService priceService;
    private final SecurityContextService securityContextService;

    private final ProductLotDTOMapper productLotDTOMapper;
    private final ProductLotTransactionDTOMapper lotTransactionDTOMapper;

    @PostMapping
    @RequirePermission("inventory.create")
    @Transactional
    public ResponseEntity<APIResponse<ProductLotDTO>> createLot(@RequestBody AddProductLotRequest lot) {
        if (lot.getSellingPrice() != null && !securityContextService.hasPermission("pricing.create")) {
            throw new AccessDeniedException("Initial selling price requires pricing.create");
        }
        CatalogMrp.validate(lot.getMrp(), lot.getSellingPrice());
        ProductLot productLot = lotService.createLot(productLotDTOMapper.toDomain(lot));
        if (lot.getSellingPrice() != null) {
            priceService.addLotPrice(StoreItemPrice.builder().itemId(productLot.getId())
                    .price(lot.getSellingPrice()).currency(productLot.getCurrency()).status(1).build())
                    .orElseThrow(() -> new IllegalStateException("Unable to save the lot selling price"));
        }
        return APIResponse.ok(productLotDTOMapper.toDTO(productLot));
    }

    @GetMapping
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<List<ProductLotDTO>>> listLots(@RequestParam Long storeId) {
        return APIResponse.ok(lotService.listLotsForStore(storeId).stream().map(productLotDTOMapper::toDTO).toList());
    }

    @GetMapping("/{id}")
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<ProductLotDTO>> getLot(@PathVariable Long id) {
        ProductLot productLot = lotService.getLotById(id);
        return APIResponse.ok(productLotDTOMapper.toDTO(productLot));
    }

    @GetMapping("/all/{storeProductId}")
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<List<ProductLotDTO>>> getAllActiveLots(
            @PathVariable("storeProductId") Long storeProductId) {
        List<ProductLotDTO> lots = lotService.getAllActiveLots(storeProductId).stream().map(productLotDTOMapper::toDTO).toList();
        return APIResponse.ok(lots);
    }

    @GetMapping("/product/{storeProductId}")
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<List<ProductLotDTO>>> getAllLots(@PathVariable Long storeProductId) {
        return APIResponse.ok(lotService.getAllLots(storeProductId).stream().map(productLotDTOMapper::toDTO).toList());
    }

    @PutMapping("/{id}")
    @RequirePermission("inventory.update")
    public ResponseEntity<APIResponse<ProductLotDTO>> updateLot(@PathVariable Long id,
                                                                @RequestBody ProductLotDTO updatedLot) {
        updatedLot.setId(id);
        CatalogMrp.validate(updatedLot.getMrp(), null);
        ProductLot lot = lotService.updateLot(productLotDTOMapper.toDomain(updatedLot));
        return APIResponse.ok(productLotDTOMapper.toDTO(lot));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("inventory.delete")
    public ResponseEntity<APIResponse<String>> deleteLot(@PathVariable Long id) {
        return lotService.deleteLot(id) ?
                APIResponse.success("Success") :
                APIResponse.error("failed", HttpStatus.NO_CONTENT);
    }

    // 🔁 Transaction APIs
    @Transactional
    @PostMapping("/{lotId}/transaction")
    @RequirePermission("inventory.update")
    public ResponseEntity<APIResponse<ProductLotTransactionDTO>> recordTransaction(
            @PathVariable Long lotId,
            @RequestParam TransactionType type,
            @RequestParam int quantity,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) String referenceId,
            @RequestParam(required = false) Long performedBy
    ) {
        Long actorId = securityContextService.getCurrentUserId();
        long by = actorId != null ? actorId : (performedBy != null ? performedBy : 0L);
        // Internal cancellations can release stock even when new operations are paused.
        if (type == TransactionType.UNBLOCK) {
            securityContextService.requireOperationalStore(lotService.getLotById(lotId).getStoreId());
        }
        ProductLotTransaction tx = lotService.recordTransaction(lotId, type, quantity,
                reason, referenceId, by);
        return APIResponse.ok(lotTransactionDTOMapper.toDTO(tx));
    }

    @GetMapping("/{lotId}/sales")
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<LotSalesSummaryDTO>> getLotSales(@PathVariable Long lotId) {
        return APIResponse.ok(lotSalesQuery.summarize(lotId));
    }

    @GetMapping("/{lotId}/transactions")
    @RequirePermission("inventory.read")
    public ResponseEntity<APIResponse<List<ProductLotTransactionDTO>>> getTransactionsForLot(@PathVariable Long lotId) {
        List<ProductLotTransactionDTO> list = lotService.getTransactionsForLot(lotId).stream()
                .map(lotTransactionDTOMapper::toDTO).toList();
        return APIResponse.ok(list);
    }
}
