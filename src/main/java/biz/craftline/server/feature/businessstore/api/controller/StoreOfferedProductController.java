package biz.craftline.server.feature.businessstore.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.businessstore.api.dto.StoreOfferedProductDTO;
import biz.craftline.server.feature.businessstore.api.dto.StoreItemPriceDTO;
import biz.craftline.server.feature.businessstore.api.mapper.StoreOfferedProductDTOMapper;
import biz.craftline.server.feature.businessstore.api.mapper.StoreItemPriceDTOMapper;
import biz.craftline.server.feature.businessstore.api.request.AddNewStoreOfferedProductRequest;
import biz.craftline.server.feature.businessstore.api.request.AssignCatalogToStoresRequest;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.service.ProductsOfferedByStoreService;
import biz.craftline.server.feature.businessstore.domain.service.StoreItemPriceService;
import biz.craftline.server.util.APIResponse;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@AllArgsConstructor
@RequestMapping("/api/store-product")
@RestController
public class StoreOfferedProductController {

    private final StoreOfferedProductDTOMapper productMapper;
    private final StoreItemPriceDTOMapper priceMapper;
    private final ProductsOfferedByStoreService storeOfferedProductService;
    private final StoreItemPriceService priceHandleService;

    private final StoreItemPriceService storeItemPriceService;


    @GetMapping
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> list() {
        List<StoreOfferedProductDTO> dtoList = storeOfferedProductService.findAll().stream()
                .map( productMapper::toDTO).toList();
        List<Long> productIds = dtoList.stream().map(StoreOfferedProductDTO::getId).toList();


        return APIResponse.success(dtoList, "Store products retrieved successfully");
    }

    @GetMapping("/{productId}")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<StoreOfferedProductDTO>> storeOfferedProductsByProductId(
            @PathVariable("productId") Long productId) {
        StoreOfferedProduct product = storeOfferedProductService.findById(productId);
        return APIResponse.success(productMapper.toDTO(product), "Product retrieved successfully");
    }

    @GetMapping("/search/{searchTerm}")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> search(
            @PathVariable("searchTerm") String searchTerm) {
        List<StoreOfferedProduct> list = storeOfferedProductService.searchProductByKeyword(searchTerm);
        List<StoreOfferedProductDTO> dtoList = list.stream()
                .map(productMapper::toDTO)
                .collect(Collectors.toList());
        return APIResponse.success(dtoList, "Store products retrieved successfully");
    }

    @GetMapping("/search/{searchTerm}/{storeId}")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> searchProductByStoreIdAndKeyword(
            @PathVariable("searchTerm") String searchTerm, @PathVariable("storeId") Long storeId) {
        List<StoreOfferedProduct> list = storeOfferedProductService.searchProductByStoreIdAndKeyword(storeId, searchTerm);
        List<StoreOfferedProductDTO> dtoList = list.stream()
                .map(productMapper::toDTO)
                .collect(Collectors.toList());
        return APIResponse.success(dtoList, "Store products retrieved successfully");
    }

    @GetMapping("/business/{businessId}")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> storeOfferedProductsByBusinessId(
            @PathVariable("businessId") Long businessId) {
        Optional<List<StoreOfferedProduct>> list = storeOfferedProductService.findProductsByBusinessId(businessId);
        List<StoreOfferedProductDTO> dtoList = list.orElseThrow().stream()
                .map(productMapper::toDTO)
                .collect(Collectors.toList());
        return APIResponse.success(dtoList, "Store products retrieved successfully");
    }

    @GetMapping("/store/{storeId}")
    @RequirePermission("store_product.read")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> storeOfferedProducts(
            @PathVariable("storeId") Long storeId) {
        Optional<List<StoreOfferedProduct>> list = storeOfferedProductService.findProductsByStoreId(storeId);
        List<StoreOfferedProductDTO> dtoList = list.orElseThrow().stream()
                .map(productMapper::toDTO)
                .collect(Collectors.toList());
        return APIResponse.success(dtoList, "Store products retrieved successfully");
    }

    @PostMapping("/save")
    @RequirePermission("store_product.create")
    public ResponseEntity<APIResponse<StoreOfferedProductDTO>> save(@RequestBody AddNewStoreOfferedProductRequest req) {
        StoreOfferedProduct product = storeOfferedProductService.save(productMapper.toDomain(req));
        return APIResponse.success(productMapper.toDTO(product),
                "Product added to store successfully",
                HttpStatus.CREATED);
    }

    @PostMapping("/add-all")
    @RequirePermission("store_product.create")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> save(
            @RequestBody List<AddNewStoreOfferedProductRequest> requests) {
        if(requests==null || requests.isEmpty()) return APIResponse.badRequest("Invalid request");

        List<StoreOfferedProduct> product = storeOfferedProductService.save(requests.stream()
                .map(productMapper::toDomain)
                .toList());
        return APIResponse.success(
                product.stream().map(productMapper::toDTO).toList(),
                "Products added to store successfully",
                HttpStatus.CREATED
        );
    }

    /**
     * Assign a business catalog product to selected stores, or all stores under the business.
     */
    @PostMapping("/assign")
    @RequirePermission("store_product.create")
    public ResponseEntity<APIResponse<List<StoreOfferedProductDTO>>> assign(
            @RequestBody AssignCatalogToStoresRequest req) {
        List<StoreOfferedProduct> created = storeOfferedProductService.assignToStores(
                req.getBusinessId(),
                req.getCatalogItemId(),
                req.getStoreIds(),
                req.isAllStores(),
                req.getAliasName(),
                req.getDescription(),
                req.getStatus());
        return APIResponse.success(
                created.stream().map(productMapper::toDTO).toList(),
                "Product assigned to stores successfully",
                HttpStatus.CREATED);
    }

    @PostMapping("/unassign")
    @RequirePermission("store_product.delete")
    public ResponseEntity<APIResponse<Integer>> unassign(@RequestBody AssignCatalogToStoresRequest req) {
        int removed = storeOfferedProductService.unassignFromStores(
                req.getBusinessId(),
                req.getCatalogItemId(),
                req.getStoreIds(),
                req.isAllStores());
        return APIResponse.success(removed, "Product unassigned from " + removed + " store(s)");
    }

    @PutMapping("/{productId}")
    @RequirePermission("store_product.update")
    public ResponseEntity<APIResponse<StoreOfferedProductDTO>> update(
            @PathVariable("productId") Long productId,
            @RequestBody AddNewStoreOfferedProductRequest req) {
        StoreOfferedProduct changes = productMapper.toDomain(req);
        if (req.getPrice() != null) {
            changes.setPrice(StoreItemPrice.builder().price(req.getPrice()).build());
        }
        StoreOfferedProduct product = storeOfferedProductService.update(productId, changes);
        return APIResponse.success(productMapper.toDTO(product), "Store product updated successfully");
    }

    @DeleteMapping("/{productId}")
    @RequirePermission("store_product.delete")
    public ResponseEntity<APIResponse<String>> delete(@PathVariable("productId") Long productId) {
        storeOfferedProductService.deleteStoreProductById(productId);
        return APIResponse.success("Deleted successfully", "Store product removed");
    }

    @GetMapping("/product-price-list/{productId}")
    @RequirePermission("pricing.read")
    public ResponseEntity<APIResponse<List<StoreItemPriceDTO>>> priceList(
            @PathVariable("productId") Long productId
    ) {
        List<StoreItemPrice> list = priceHandleService.findAllByStoreProductId(productId);
        List<StoreItemPriceDTO> dtoList = list.stream()
                .map(priceMapper::toDTO)
                .collect(Collectors.toList());
        return APIResponse.success(dtoList);
    }

}
