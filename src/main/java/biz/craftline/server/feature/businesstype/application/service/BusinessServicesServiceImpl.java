package biz.craftline.server.feature.businesstype.application.service;

import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.enums.Status;
import biz.craftline.server.feature.businesstype.domain.model.BusinessService;
import biz.craftline.server.feature.businesstype.domain.model.BusinessType;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import biz.craftline.server.feature.businesstype.domain.service.BusinessServicesService;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessTypeEntity;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import biz.craftline.server.feature.businesstype.infra.mapper.BusinessServiceEntityMapper;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessTypeJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.CategoryJpaRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import biz.craftline.server.feature.businesstype.infra.entity.BrandEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BrandJpaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@Service
public class BusinessServicesServiceImpl implements BusinessServicesService {


    @Autowired
    BusinessServicesJpaRepository repository;

    @Autowired
    BusinessTypeJpaRepository businessTypeJpaRepository;

    @Autowired
    BrandJpaRepository brandRepository;


    @Autowired
    BusinessServiceEntityMapper mapper;

    @Autowired
    CategoryJpaRepository categoryJpaRepository;

    @Autowired
    CatalogBusinessOwnership catalogOwnership;

    @Override
    public List<BusinessService> findAll() {
        return repository.findAll().stream()
                .map(mapper::toDomain)
                .filter(s -> catalogOwnership.isVisibleToCaller(s.getBusinessId()))
                .toList();
    }

    @Override
    @Transactional
    public void deleteServiceById(Long id) {
        BusinessServiceEntity bs = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Business Service not found, id: %d".formatted(id)));
        catalogOwnership.assertCanMutate(bs.getBusinessId());
        bs.setStatus(Status.DELETED.getCode());
        repository.save(bs);
    }

    @Override
    public Optional<BusinessService> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain).map(s -> {
            catalogOwnership.assertCanRead(s.getBusinessId());
            return s;
        });
    }

    @Override
    @Transactional
    public BusinessService save(BusinessService businessService) {
        businessService.setBusinessId(
                catalogOwnership.resolveBusinessIdForCreate(businessService.getBusinessId()));
        assertUniqueServiceName(businessService.getBusinessId(), businessService.getServiceName(), null);
        CatalogMrp.validate(businessService.getMrp(), businessService.getAmount());
        businessService.setSearchNames(biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.clean(
                businessService.getSearchNames() == null ? java.util.List.of() : businessService.getSearchNames()));
        businessService.setVisitLocation(
                biz.craftline.server.feature.ordermanagement.application.service.VisitLocations
                        .normalizeService(businessService.getVisitLocation()));
        businessService.setCoverage(biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage
                .normalize(businessService.getCoverage(), false));
        if (businessService.getMinCost() != null && businessService.getMinCost() < 0)
            throw new IllegalArgumentException("Minimum cost cannot be negative");
        if (businessService.getMinCost() != null && businessService.getAmount() != null
                && businessService.getAmount() < businessService.getMinCost())
            throw new IllegalArgumentException("Selling price cannot be below minimum cost");
        BusinessServiceEntity entity = getBusinessServiceEntity(businessService);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    @Transactional
    public List<BusinessService> save(List<BusinessService> businessServices) {
        return businessServices.stream().map(this::save).toList();
    }


    private BusinessServiceEntity getBusinessServiceEntity(BusinessService service) {
        BusinessServiceEntity entity = mapper.toEntity(service);
        entity.setBusinessId(service.getBusinessId());

        List<CategoryEntity> categoryList = getCategoryList(service.getCategories());
        entity.setCategories(categoryList != null ? categoryList : new ArrayList<>());

        List<BusinessTypeEntity> businessTypes = resolveBusinessTypes(service);
        entity.setBrands(resolveBrands(service.getBrands()));
        entity.setBusinessTypes(businessTypes);
        entity.setBusinessType(businessTypes.get(0));
        return entity;
    }

    private List<BrandEntity> resolveBrands(List<Brand> brands) {
        if (brands == null || brands.isEmpty()) return new ArrayList<>();
        List<Long> ids = CatalogTaxonomyIds.resolve(brands.stream().map(Brand::getId).toList(), null);
        List<BrandEntity> found = brandRepository.findAllById(ids);
        if (found.size() != ids.size()) throw new EntityNotFoundException("Brand not valid");
        return new ArrayList<>(found);
    }

    private List<BusinessTypeEntity> resolveBusinessTypes(BusinessService service) {
        List<Long> ids = CatalogTaxonomyIds.resolve(
                service.getBusinessTypes() == null ? null
                        : service.getBusinessTypes().stream().map(BusinessType::getId).toList(),
                service.getBusinessType() != null ? service.getBusinessType().getId() : null);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("businessTypeId is required");
        }
        List<BusinessTypeEntity> resolved = new ArrayList<>();
        for (Long id : ids) {
            resolved.add(businessTypeJpaRepository.findById(id)
                    .orElseThrow(() -> new EntityNotFoundException("BusinessType not valid")));
        }
        return resolved;
    }

    private List<CategoryEntity> getCategoryList(List<Category> categories) {
        if (categories != null && !categories.isEmpty()) {
            List<Long> catIds = categories.stream()
                    .map(Category::getId)
                    .filter(Objects::nonNull)
                    .toList();
            return categoryJpaRepository.findAllByIdIn(new HashSet<>(catIds));
        }
        return null;
    }

    private BusinessTypeEntity getBusinessTypeEntity(BusinessType businessType) {
        if (businessType == null || businessType.getId() == null) {
            throw new IllegalArgumentException("businessTypeId is required");
        }
        if (businessType.getId() <= 0) {
            throw new IllegalArgumentException("businessTypeId is required");
        }
        return businessTypeJpaRepository
                .findById(businessType.getId())
                .orElseThrow(() -> new EntityNotFoundException("BusinessType not valid"));
    }

    @Override
    public List<BusinessService> searchByKeywordAndBusinessType(Long businessTypeId, String keyword) {
        return repository.findByAssignedBusinessTypeId(businessTypeId)
                .stream()
                .map(mapper::toDomain)
                .filter(s -> catalogOwnership.isVisibleToCaller(s.getBusinessId()))
                .filter(s -> matchesService(s, keyword))
                .toList();
    }

    @Override
    public List<BusinessService> findBySearch(String keyword) {
        return repository.findAll().stream()
                .map(mapper::toDomain)
                .filter(s -> catalogOwnership.isVisibleToCaller(s.getBusinessId()))
                .filter(s -> matchesService(s, keyword))
                .toList();
    }

    private boolean matchesService(BusinessService service, String keyword) {
        java.util.List<String> fields = new java.util.ArrayList<>();
        fields.add(service.getServiceName());
        fields.add(service.getDescription());
        fields.addAll(biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.orEmpty(service.getSearchNames()));
        if (service.getCategories() != null) service.getCategories().forEach(category -> fields.add(category.getName()));
        if (service.getBrands() != null) service.getBrands().forEach(brand -> fields.add(brand.getName()));
        return biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.matches(keyword, fields);
    }

    @Override
    public List<BusinessService> findByBusinessTypeId(Long businessTypeId) {
        return repository.findByAssignedBusinessTypeId(businessTypeId).stream()
                .map(mapper::toDomain)
                .filter(s -> catalogOwnership.isVisibleToCaller(s.getBusinessId()))
                .toList();
    }

    @Override
    public List<BusinessService> findByBusinessId(Long businessId) {
        catalogOwnership.assertCanRead(businessId);
        return repository.findByBusinessId(businessId).stream().map(mapper::toDomain).toList();
    }

    @Override
    @Transactional
    public BusinessService update(BusinessService businessService) {
        BusinessServiceEntity service = repository.findById(businessService.getId())
                .orElseThrow(() -> new IllegalArgumentException("Invalid Business Service ID: " + businessService.getId()));
        catalogOwnership.assertCanMutate(service.getBusinessId());

        if (businessService.getServiceName() != null) {
            assertUniqueServiceName(service.getBusinessId(), businessService.getServiceName(), service.getId());
            service.setServiceName(businessService.getServiceName());
        }

        if (businessService.getDescription() != null)
            service.setDescription(businessService.getDescription());
        if (businessService.getSearchNames() != null)
            service.setSearchNames(biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames.clean(businessService.getSearchNames()));

        service.setStatus(businessService.getStatus());

        if (businessService.getDuration() != null)
            service.setDuration(businessService.getDuration());
        if (businessService.getAmount() != null)
            service.setAmount(businessService.getAmount());
        if (businessService.getMrp() != null)
            service.setMrp(businessService.getMrp());
        if (businessService.getMinCost() != null)
            service.setMinCost(businessService.getMinCost());
        if (businessService.getVisitLocation() != null)
            service.setVisitLocation(biz.craftline.server.feature.ordermanagement.application.service.VisitLocations
                    .normalizeService(businessService.getVisitLocation()));
        if (businessService.getCoverage() != null)
            service.setCoverage(biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage
                    .normalize(businessService.getCoverage(), false));
        CatalogMrp.validate(service.getMrp(), service.getAmount());
        if (service.getMinCost() != null && service.getMinCost() < 0)
            throw new IllegalArgumentException("Minimum cost cannot be negative");
        if (service.getMinCost() != null && service.getAmount() != null && service.getAmount() < service.getMinCost())
            throw new IllegalArgumentException("Selling price cannot be below minimum cost");
        if (businessService.getGstDefaults() != null)
            service.setGstDefaults(businessService.getGstDefaults());
        if (businessService.getSacCode() != null)
            service.setSacCode(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeHsn(businessService.getSacCode()));
        if (businessService.getTaxClassification() != null)
            service.setTaxClassification(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeClassification(businessService.getTaxClassification()));

        if (businessService.getCurrency() != null)
            service.setCurrency(businessService.getCurrency());

        // Legacy clients omit brandIds. An explicit empty list removes all assignments.
        if (businessService.getBrands() != null) service.setBrands(resolveBrands(businessService.getBrands()));
        if ((businessService.getBusinessTypes() != null && !businessService.getBusinessTypes().isEmpty())
                || (businessService.getBusinessType() != null && businessService.getBusinessType().getId() != null)) {
            List<BusinessTypeEntity> businessTypes = resolveBusinessTypes(businessService);
            service.setBusinessTypes(businessTypes);
            service.setBusinessType(businessTypes.get(0));
        }

        if (businessService.getCategories() != null &&
                !businessService.getCategories().isEmpty()) {

            Set<Long> newCategoryIds = businessService.getCategories().stream()
                    .map(Category::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            Set<Long> existingCategoryIds = service.getCategories().stream()
                    .map(CategoryEntity::getId)
                    .collect(Collectors.toSet());

            if (!existingCategoryIds.equals(newCategoryIds)) {
                service.setCategories(
                        categoryJpaRepository.findAllByIdIn(newCategoryIds)
                );
            }
        } else {
            service.setCategories(new ArrayList<>());
        }

        return mapper.toDomain(repository.save(service));
    }

    private void assertUniqueServiceName(Long businessId, String name, Long excludeId) {
        boolean duplicate;
        if (excludeId == null) {
            duplicate = businessId == null
                    ? repository.existsByBusinessIdIsNullAndServiceNameIgnoreCase(name)
                    : repository.existsByBusinessIdAndServiceNameIgnoreCase(businessId, name);
        } else {
            duplicate = businessId == null
                    ? repository.existsByBusinessIdIsNullAndServiceNameIgnoreCaseAndIdNot(name, excludeId)
                    : repository.existsByBusinessIdAndServiceNameIgnoreCaseAndIdNot(businessId, name, excludeId);
        }
        catalogOwnership.assertUniqueName("Service", name, duplicate);
    }
}

