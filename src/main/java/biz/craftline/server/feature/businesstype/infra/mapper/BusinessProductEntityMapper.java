package biz.craftline.server.feature.businesstype.infra.mapper;

import biz.craftline.server.feature.businesstype.domain.model.BusinessProduct;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BusinessProductEntityMapper {

    @Autowired
    CategoryEntityMapper mapper;

    @Autowired
    BusinessTypeEntityMapper businessTypeEntityMapper;

    @Lazy
    @Autowired
    BrandEntityMapper brandEntityMapper;

    public BusinessProductEntity toEntity(BusinessProduct domain) {
        BusinessProductEntity entity = new BusinessProductEntity();
        entity.setId(domain.getId());
        entity.setName(domain.getName());
        entity.setDescription(domain.getDescription());
        entity.setSearchNames(domain.getSearchNames());
        entity.setStatus(domain.getStatus());
        entity.setBusinessId(domain.getBusinessId());
        entity.setAmount(domain.getAmount());
        entity.setMrp(domain.getMrp());
        entity.setGstDefaults(domain.getGstDefaults());
        entity.setHsnCode(domain.getHsnCode());
        entity.setTaxClassification(domain.getTaxClassification());
        entity.setCategories(domain.getCategories() != null
                ? domain.getCategories().stream().map(mapper::toEntity).toList()
                : List.of());
        entity.setCurrency(domain.getCurrency());
        entity.setThumbnailUrl(domain.getThumbnailUrl());
        entity.setGalleryUrls(domain.getGalleryUrls());
        return entity;
    }

    public BusinessProduct toDomain(BusinessProductEntity entity) {
        return BusinessProduct.builder()
                .id(entity.getId())
                .name(entity.getName())
                .description(entity.getDescription())
                .searchNames(entity.getSearchNames())
                .status(entity.getStatus())
                .businessId(entity.getBusinessId())
                .businessType(entity.getBusinessType() != null
                        ? businessTypeEntityMapper.toDomain(entity.getBusinessType()) : null)
                .businessTypes(mapBusinessTypes(entity))
                .categories(entity.getCategories() != null
                        ? entity.getCategories().stream().map(mapper::toDomain).toList()
                        : List.of())
                .amount(entity.getAmount())
                .mrp(entity.getMrp())
                .gstDefaults(entity.getGstDefaults())
                .hsnCode(entity.getHsnCode())
                .taxClassification(entity.getTaxClassification())
                .currency(entity.getCurrency())
                .brand(entity.getBrand() != null ? BrandEntityMapper.toDomain(entity.getBrand()) : null)
                .brands(mapBrands(entity))
                .thumbnailUrl(entity.getThumbnailUrl())
                .galleryUrls(entity.getGalleryUrls())
                .build();
    }

    private List<biz.craftline.server.feature.businesstype.domain.model.BusinessType> mapBusinessTypes(
            BusinessProductEntity entity) {
        if (entity.getBusinessTypes() != null && !entity.getBusinessTypes().isEmpty()) {
            return entity.getBusinessTypes().stream().map(businessTypeEntityMapper::toDomain).toList();
        }
        return entity.getBusinessType() != null
                ? List.of(businessTypeEntityMapper.toDomain(entity.getBusinessType())) : List.of();
    }

    private List<biz.craftline.server.feature.businesstype.domain.model.Brand> mapBrands(BusinessProductEntity entity) {
        if (entity.getBrands() != null && !entity.getBrands().isEmpty()) {
            return entity.getBrands().stream().map(BrandEntityMapper::toDomain).toList();
        }
        return entity.getBrand() != null ? List.of(BrandEntityMapper.toDomain(entity.getBrand())) : List.of();
    }
}
