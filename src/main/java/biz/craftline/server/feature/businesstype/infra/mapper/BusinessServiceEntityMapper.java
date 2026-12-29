package biz.craftline.server.feature.businesstype.infra.mapper;

import biz.craftline.server.feature.businesstype.domain.model.BusinessService;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BusinessServiceEntityMapper {

    @Autowired
    BusinessTypeEntityMapper mapper;

    @Autowired
    CategoryEntityMapper categoryEntityMapper;

    public BusinessServiceEntity toEntity(BusinessService domain) {
        BusinessServiceEntity entity = new BusinessServiceEntity();
        entity.setId(domain.getId());
        entity.setServiceName(domain.getServiceName());
        entity.setDescription(domain.getDescription());
        entity.setSearchNames(domain.getSearchNames());
        entity.setStatus(domain.getStatus() != null ? domain.getStatus() : 0);
        entity.setBusinessId(domain.getBusinessId());
        entity.setAmount(domain.getAmount()); // null = no business default price
        entity.setMrp(domain.getMrp());
        entity.setMinCost(domain.getMinCost());
        entity.setVisitLocation(domain.getVisitLocation());
        entity.setCoverage(domain.getCoverage());
        entity.setGstDefaults(domain.getGstDefaults());
        entity.setSacCode(domain.getSacCode());
        entity.setTaxClassification(domain.getTaxClassification());
        entity.setBusinessType(mapper.toEntity(domain.getBusinessType()));
        entity.setCurrency(domain.getCurrency());
        List<CategoryEntity> categoryEntityList = domain.getCategories() != null ?
                domain.getCategories().stream().map(c -> categoryEntityMapper.toEntity(c)).toList()
                : null;
        entity.setCategories(categoryEntityList);
        entity.setDuration(domain.getDuration());
        entity.setThumbnailUrl(domain.getThumbnailUrl());
        entity.setGalleryUrls(domain.getGalleryUrls());
        return entity;
    }

    public BusinessService toDomain(BusinessServiceEntity entity) {
        return BusinessService.builder()
                .id(entity.getId())
                .serviceName(entity.getServiceName())
                .description(entity.getDescription())
                .searchNames(entity.getSearchNames())
                .status(entity.getStatus())
                .businessId(entity.getBusinessId())
                .businessType(mapper.toDomain(entity.getBusinessType()))
                .businessTypes(mapBusinessTypes(entity))
                .brands(entity.getBrands() == null ? List.of()
                        : entity.getBrands().stream().map(BrandEntityMapper::toDomain).toList())
                .amount(entity.getAmount())
                .mrp(entity.getMrp())
                .minCost(entity.getMinCost())
                .visitLocation(entity.getVisitLocation())
                .coverage(entity.getCoverage())
                .gstDefaults(entity.getGstDefaults())
                .sacCode(entity.getSacCode())
                .taxClassification(entity.getTaxClassification())
                .currency(entity.getCurrency())
                .categories(entity.getCategories() != null ? entity.getCategories()
                        .stream().map(c -> categoryEntityMapper.toDomain(c)).toList() : null)
                .duration(entity.getDuration())
                .thumbnailUrl(entity.getThumbnailUrl())
                .galleryUrls(entity.getGalleryUrls())
                .build();
    }

    public BusinessService toUpdate(BusinessService old, BusinessService updated) {
        if (updated.getServiceName() != null) old.setServiceName(updated.getServiceName());
        if (updated.getDescription() != null) old.setDescription(updated.getDescription());
        if (updated.getStatus() != null) old.setStatus(updated.getStatus());
        if (updated.getBusinessId() != null) old.setBusinessId(updated.getBusinessId());
        if (updated.getBusinessType() != null) old.setBusinessType(updated.getBusinessType());
        if (updated.getBusinessTypes() != null) old.setBusinessTypes(updated.getBusinessTypes());
        if (updated.getAmount() != null) old.setAmount(updated.getAmount());
        if (updated.getMrp() != null) old.setMrp(updated.getMrp());
        if (updated.getMinCost() != null) old.setMinCost(updated.getMinCost());
        if (updated.getVisitLocation() != null) old.setVisitLocation(updated.getVisitLocation());
        if (updated.getCoverage() != null) old.setCoverage(updated.getCoverage());
        if (updated.getGstDefaults() != null) old.setGstDefaults(updated.getGstDefaults());
        if (updated.getSacCode() != null) old.setSacCode(updated.getSacCode());
        if (updated.getTaxClassification() != null) old.setTaxClassification(updated.getTaxClassification());
        if (updated.getCurrency() != null) old.setCurrency(updated.getCurrency());
        if (updated.getCategories() != null) old.setCategories(updated.getCategories());
        if (updated.getDuration() != null) old.setDuration(updated.getDuration());
        if (updated.getThumbnailUrl() != null) old.setThumbnailUrl(updated.getThumbnailUrl());
        if (updated.getGalleryUrls() != null) old.setGalleryUrls(updated.getGalleryUrls());
        return old;
    }

    private List<biz.craftline.server.feature.businesstype.domain.model.BusinessType> mapBusinessTypes(
            BusinessServiceEntity entity) {
        if (entity.getBusinessTypes() != null && !entity.getBusinessTypes().isEmpty()) {
            return entity.getBusinessTypes().stream().map(mapper::toDomain).toList();
        }
        return entity.getBusinessType() != null
                ? List.of(mapper.toDomain(entity.getBusinessType())) : List.of();
    }
}
