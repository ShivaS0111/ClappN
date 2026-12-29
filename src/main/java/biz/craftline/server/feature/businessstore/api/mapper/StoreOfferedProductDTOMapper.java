package biz.craftline.server.feature.businessstore.api.mapper;

import biz.craftline.server.feature.businessstore.api.dto.StoreItemPriceDTO;
import biz.craftline.server.feature.businessstore.api.dto.StoreOfferedProductDTO;
import biz.craftline.server.feature.businessstore.api.request.AddNewStoreOfferedProductRequest;
import biz.craftline.server.feature.businessstore.domain.model.Currency;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedProduct;
import biz.craftline.server.feature.businesstype.domain.model.BusinessProduct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class StoreOfferedProductDTOMapper {

    @Lazy
    @Autowired
    StoreItemPriceDTOMapper storeItemPriceDTOMapper;

    public StoreOfferedProductDTO toDTO(StoreOfferedProduct product) {
        StoreOfferedProductDTO dto = new StoreOfferedProductDTO();
        dto.setId(product.getId());
        dto.setAliasName(product.getAliasName());
        dto.setDescription(product.getDescription());
        dto.setBusinessId(product.getBusinessId());
        dto.setStoreId(product.getStoreId());
        dto.setStatus(product.getStatus());
        dto.setBusinessProductId(product.getBusinessProductId());
        dto.setGstDefaults(product.getGstDefaults());
        dto.setMrp(product.getMrp());
        dto.setCreatedBy(product.getCreatedBy());
        dto.setCreatedAt(product.getCreatedAt());
        dto.setUpdatedAt(product.getUpdatedAt());
        dto.setThumbnailUrl(product.getThumbnailUrl());
        dto.setGalleryUrls(product.getGalleryUrls());
        if(product.getPrice()!=null){
            dto.setPrice(storeItemPriceDTOMapper.toDTO(product.getPrice()));
        }
        dto.setStockTracked(product.getStockTracked());
        return dto;
    }

    public StoreOfferedProduct toDomain(AddNewStoreOfferedProductRequest req) {
        StoreOfferedProduct dto = new StoreOfferedProduct();
        dto.setAliasName(req.getAliasName());
        dto.setDescription(req.getDescription());
        dto.setStatus(req.getStatus());
        dto.setStoreId(req.getStoreId());
        dto.setBusinessId(req.getBusinessId());
        dto.setBusinessProductId(req.getBusinessProductId());
        dto.setCreatedBy(req.getCreatedBy());
        dto.setThumbnailUrl(req.getThumbnailUrl());
        dto.setGalleryUrls(req.getGalleryUrls());
        if (req.getPrice() != null) {
            dto.setPrice(StoreItemPrice.builder().price(req.getPrice()).build());
        }
        return dto;
    }
}
