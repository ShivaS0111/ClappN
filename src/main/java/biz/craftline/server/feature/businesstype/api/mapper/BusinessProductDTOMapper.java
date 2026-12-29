package biz.craftline.server.feature.businesstype.api.mapper;

import biz.craftline.server.feature.businesstype.api.dto.BusinessProductDTO;
import biz.craftline.server.feature.businesstype.api.dto.BusinessTypeDTO;
import biz.craftline.server.feature.businesstype.api.request.AddNewBusinessProductRequest;
import biz.craftline.server.feature.businesstype.application.service.CatalogTaxonomyIds;
import biz.craftline.server.feature.businesstype.domain.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BusinessProductDTOMapper {

    @Lazy
    @Autowired
    BusinessTypeDTOMapper businessTypeDTOMapper;

    public BusinessProductDTO toDTO(BusinessProduct domain) {
        return BusinessProductDTO.builder()
                .id(domain.getId())
                .name(domain.getName())
                .desc(domain.getDescription())
                .searchNames(domain.getSearchNames())
                .status(domain.getStatus())
                .businessId(domain.getBusinessId())
                .businessType(domain.getBusinessType() != null
                        ? businessTypeDTOMapper.toDTO(domain.getBusinessType()) : null)
                .businessTypes(mapBusinessTypes(domain.getBusinessTypes(), domain.getBusinessType()))
                .categories(domain.getCategories())
                .amount(domain.getAmount())
                .mrp(domain.getMrp())
                .gstDefaults(domain.getGstDefaults())
                .hsnCode(domain.getHsnCode())
                .taxClassification(domain.getTaxClassification())
                .currency(domain.getCurrency())
                .brand(domain.getBrand())
                .brands(mapBrands(domain.getBrands(), domain.getBrand()))
                .thumbnailUrl(domain.getThumbnailUrl())
                .galleryUrls(domain.getGalleryUrls())
                .build();
    }

    public BusinessProduct toDomain(BusinessProductDTO dto) {
        return BusinessProduct.builder()
                .id(dto.getId())
                .name(dto.getName())
                .description(dto.getDesc())
                .searchNames(dto.getSearchNames())
                .status(dto.getStatus())
                .businessId(dto.getBusinessId())
                .businessType(dto.getBusinessType() != null
                        ? businessTypeDTOMapper.toDomain(dto.getBusinessType()) : null)
                .businessTypes(dto.getBusinessTypes() != null
                        ? dto.getBusinessTypes().stream().map(businessTypeDTOMapper::toDomain).toList()
                        : List.of())
                .categories(dto.getCategories())
                .amount(dto.getAmount())
                .mrp(dto.getMrp())
                .gstDefaults(dto.getGstDefaults())
                .hsnCode(dto.getHsnCode())
                .taxClassification(dto.getTaxClassification())
                .currency(dto.getCurrency())
                .brand(dto.getBrand())
                .brands(dto.getBrands() != null ? dto.getBrands() : List.of())
                .thumbnailUrl(dto.getThumbnailUrl())
                .galleryUrls(dto.getGalleryUrls())
                .build();
    }

    public BusinessProduct toDomain(AddNewBusinessProductRequest dto) {
        List<Long> businessTypeIds = CatalogTaxonomyIds.resolve(dto.getBusinessTypeIds(), dto.getBusinessTypeId());
        List<Long> brandIds = CatalogTaxonomyIds.resolve(dto.getBrandIds(), dto.getBrandId());
        return BusinessProduct.builder()
                .name(dto.getName())
                .description(dto.getDesc())
                .searchNames(dto.getSearchNames())
                .businessId(dto.getBusinessId())
                .businessType(businessTypeIds.isEmpty()
                        ? null : BusinessType.builder().id(businessTypeIds.get(0)).build())
                .businessTypes(businessTypeIds.stream()
                        .map(id -> BusinessType.builder().id(id).build()).toList())
                .brand(brandIds.isEmpty() ? null : Brand.builder().id(brandIds.get(0)).build())
                .brands(brandIds.stream().map(id -> Brand.builder().id(id).build()).toList())
                .categories((dto.getCategories() != null ? dto.getCategories() : List.<Long>of()).stream()
                        .map(catId -> Category.builder().id(catId).build()).toList())
                .amount(dto.getAmount())
                .mrp(dto.getMrp())
                .gstDefaults(dto.getGstDefaults())
                .hsnCode(dto.getHsnCode())
                .taxClassification(dto.getTaxClassification())
                .currency(dto.getCurrency())
                .status(dto.getStatus())
                .thumbnailUrl(dto.getThumbnailUrl())
                .galleryUrls(dto.getGalleryUrls())
                .build();
    }

    private List<BusinessTypeDTO> mapBusinessTypes(List<BusinessType> types, BusinessType primary) {
        if (types != null && !types.isEmpty()) {
            return types.stream().filter(type -> type != null && type.getId() != null)
                    .map(businessTypeDTOMapper::toDTO).toList();
        }
        return primary != null && primary.getId() != null
                ? List.of(businessTypeDTOMapper.toDTO(primary)) : List.of();
    }

    private List<Brand> mapBrands(List<Brand> brands, Brand primary) {
        if (brands != null && !brands.isEmpty()) {
            return brands.stream().filter(brand -> brand != null && brand.getId() != null).toList();
        }
        return primary != null && primary.getId() != null ? List.of(primary) : List.of();
    }
}
