package biz.craftline.server.feature.businessstore.api.mapper;

import biz.craftline.server.feature.businessstore.api.dto.StoreOfferedServiceDTO;
import biz.craftline.server.feature.businessstore.api.request.AddNewStoreOfferedServiceRequest;
import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StoreOfferedServiceDTOMapper {

    private final StoreItemPriceDTOMapper priceMapper;

    public StoreOfferedService toDomain(StoreOfferedServiceDTO dto) {
        StoreOfferedService service = new StoreOfferedService();
        service.setId(dto.getId());
        service.setAliasName(dto.getAliasName());
        service.setDescription(dto.getDescription());
        service.setStatus(dto.getStatus());
        service.setBusinessId(dto.getBusinessId());
        service.setBusinessServiceId(dto.getBusinessServiceId());
        service.setVisitLocation(dto.getVisitLocation());
        service.setCoverage(dto.getCoverage());
        service.setCreatedBy(dto.getCreatedBy());
        service.setCreatedAt(dto.getCreatedAt());
        service.setUpdatedAt(dto.getUpdatedAt());
        service.setThumbnailUrl(dto.getThumbnailUrl());
        service.setGalleryUrls(dto.getGalleryUrls());
        return service;
    }

    public StoreOfferedServiceDTO toDTO(StoreOfferedService service) {

        StoreOfferedServiceDTO dto = new StoreOfferedServiceDTO();
        dto.setId(service.getId());
        dto.setAliasName(service.getAliasName());
        dto.setDescription(service.getDescription());
        dto.setStatus(service.getStatus());
        dto.setStoreId(service.getStoreId());
        dto.setBusinessId(service.getBusinessId());
        dto.setBusinessServiceId(service.getBusinessServiceId());
        dto.setVisitLocation(service.getVisitLocation());
        dto.setCoverage(service.getCoverage());
        dto.setGstDefaults(service.getGstDefaults());
        dto.setMrp(service.getMrp());
        dto.setMinCost(service.getMinCost());
        dto.setCreatedBy(service.getCreatedBy());
        dto.setCreatedAt(service.getCreatedAt());
        dto.setUpdatedAt(service.getUpdatedAt());
        dto.setThumbnailUrl(service.getThumbnailUrl());
        dto.setGalleryUrls(service.getGalleryUrls());
        if (service.getPrice() != null) {
            dto.setPrice(priceMapper.toDTO(service.getPrice()));
        }
        return dto;
    }

    public StoreOfferedService toDomain(AddNewStoreOfferedServiceRequest req) {
        StoreOfferedService service = new StoreOfferedService();
        service.setAliasName(req.getAliasName());
        service.setDescription(req.getDescription());
        service.setStatus(req.getStatus());
        service.setStoreId(req.getStoreId());
        service.setBusinessId(req.getBusinessId());
        service.setBusinessServiceId(req.getBusinessServiceId());
        service.setVisitLocation(req.getVisitLocation());
        service.setCoverage(req.getCoverage());
        service.setThumbnailUrl(req.getThumbnailUrl());
        service.setGalleryUrls(req.getGalleryUrls());
        if (req.getSellingPrice() != null) {
            service.setPrice(StoreItemPrice.builder().price(req.getSellingPrice()).build());
        }
        return service;
    }
}
