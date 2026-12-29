package biz.craftline.server.feature.businesstype.api.mapper;

import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.api.dto.BusinessServiceDTO;
import biz.craftline.server.feature.businesstype.api.dto.BusinessTypeDTO;
import biz.craftline.server.feature.businesstype.api.dto.CategoryDTO;
import biz.craftline.server.feature.businesstype.api.request.AddNewBusinessServiceRequest;
import biz.craftline.server.feature.businesstype.application.service.CatalogTaxonomyIds;
import biz.craftline.server.feature.businesstype.domain.model.BusinessService;
import biz.craftline.server.feature.businesstype.domain.model.BusinessType;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import biz.craftline.server.feature.businesstype.domain.service.CategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BusinessServiceDTOMapper {

    @Lazy
    @Autowired
    BusinessTypeDTOMapper businessTypeDTOMapper;

    @Lazy
    @Autowired
    CategoryDTOMapper categoryDTOMapper;

    @Autowired
    CategoryService categoryService;

    public BusinessServiceDTO toDTO(BusinessService domain) {
        return BusinessServiceDTO.builder()
                .id(domain.getId())
                .name(domain.getServiceName())
                .desc(domain.getDescription())
                .status(domain.getStatus() != null ? domain.getStatus() : 0)
                .businessId(domain.getBusinessId())
                .businessType(domain.getBusinessType() != null
                        ? businessTypeDTOMapper.toDTO(domain.getBusinessType()) : null)
                .businessTypes(mapBusinessTypes(domain.getBusinessTypes(), domain.getBusinessType()))
                .brands(domain.getBrands())
                .amount(domain.getAmount())
                .mrp(domain.getMrp())
                .minCost(domain.getMinCost())
                .visitLocation(domain.getVisitLocation())
                .coverage(domain.getCoverage())
                .gstDefaults(domain.getGstDefaults())
                .sacCode(domain.getSacCode())
                .taxClassification(domain.getTaxClassification())
                .currency(domain.getCurrency())
                .categories(domain.getCategories() != null ? domain.getCategories()
                        .stream().map(c -> {
                            CategoryDTO c1 = categoryDTOMapper.toDTO(c);
                            c1.setChildren(null);
                            return c1;
                        }).toList() : List.of())
                .duration(domain.getDuration())
                .searchNames(domain.getSearchNames())
                .thumbnailUrl(domain.getThumbnailUrl())
                .galleryUrls(domain.getGalleryUrls())
                .build();
    }

    public BusinessService toDomain(BusinessServiceDTO dto) {
        return BusinessService.builder()
                .id(dto.getId())
                .serviceName(dto.getName())
                .description(dto.getDesc())
                .searchNames(dto.getSearchNames())
                .status(dto.getStatus() != null ? dto.getStatus() : 0)
                .businessId(dto.getBusinessId())
                .businessType(dto.getBusinessType() != null
                        ? businessTypeDTOMapper.toDomain(dto.getBusinessType()) : null)
                .businessTypes(dto.getBusinessTypes() != null
                        ? dto.getBusinessTypes().stream().map(businessTypeDTOMapper::toDomain).toList()
                        : List.of())
                .brands(dto.getBrands())
                .amount(dto.getAmount())
                .mrp(dto.getMrp())
                .minCost(dto.getMinCost())
                .visitLocation(dto.getVisitLocation())
                .coverage(dto.getCoverage())
                .gstDefaults(dto.getGstDefaults())
                .sacCode(dto.getSacCode())
                .taxClassification(dto.getTaxClassification())
                .currency(dto.getCurrency())
                .categories(dto.getCategories() != null ? dto.getCategories()
                        .stream().map(c -> {
                            Category c1 = categoryDTOMapper.toDomain(c);
                            c1.setChildren(null);
                            return c1;
                        }).toList() : List.of())
                .duration(dto.getDuration())
                .thumbnailUrl(dto.getThumbnailUrl())
                .galleryUrls(dto.getGalleryUrls())
                .build();
    }

    public BusinessService toDomain(AddNewBusinessServiceRequest dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new IllegalArgumentException("Service name is required");
        }
        List<Long> businessTypeIds = CatalogTaxonomyIds.resolve(dto.getBusinessTypeIds(), dto.getBusinessTypeId());
        if (businessTypeIds.isEmpty()) {
            throw new IllegalArgumentException("businessTypeId is required");
        }

        List<Category> categoryList = dto.getCategoryIds() != null ?
                categoryService.findAllByIds(dto.getCategoryIds()).stream().peek(c -> c.setChildren(null)).toList()
                : List.of();

        return BusinessService.builder()
                .serviceName(dto.getName())
                .description(dto.getDesc())
                .searchNames(dto.getSearchNames())
                .businessId(dto.getBusinessId())
                .amount(dto.getAmount())
                .mrp(dto.getMrp())
                .minCost(dto.getMinCost())
                .visitLocation(dto.getVisitLocation())
                .coverage(dto.getCoverage())
                .gstDefaults(dto.getGstDefaults())
                .sacCode(dto.getSacCode())
                .taxClassification(dto.getTaxClassification())
                .brands(dto.getBrandIds() == null ? null : CatalogTaxonomyIds.resolve(dto.getBrandIds(), null)
                        .stream().map(id -> Brand.builder().id(id).build()).toList())
                .businessType(BusinessType.builder().id(businessTypeIds.get(0)).build())
                .businessTypes(businessTypeIds.stream()
                        .map(id -> BusinessType.builder().id(id).build()).toList())
                .currency(dto.getCurrency())
                .status(dto.getStatus() != null ? dto.getStatus() : 0)
                .categories(categoryList)
                .duration(dto.getDuration())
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
}
