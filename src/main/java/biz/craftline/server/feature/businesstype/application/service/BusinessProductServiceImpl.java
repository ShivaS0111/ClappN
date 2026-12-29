package biz.craftline.server.feature.businesstype.application.service;

import biz.craftline.server.enums.Status;
import biz.craftline.server.feature.businesstype.domain.model.CatalogSearchNames;
import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.domain.model.BusinessProduct;
import biz.craftline.server.feature.businesstype.domain.model.BusinessType;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import biz.craftline.server.feature.businesstype.domain.service.BusinessProductsService;
import biz.craftline.server.feature.businesstype.infra.entity.BrandEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessTypeEntity;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import biz.craftline.server.feature.businesstype.infra.mapper.BusinessProductEntityMapper;
import biz.craftline.server.feature.businesstype.infra.repository.BrandJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessTypeJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.CategoryJpaRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@AllArgsConstructor
@Service
public class BusinessProductServiceImpl implements BusinessProductsService {


    @Autowired
    BusinessProductJpaRepository repository;

    @Autowired
    BusinessTypeJpaRepository businessTypeJpaRepository;

    @Autowired
    BrandJpaRepository brandJpaRepository;

    @Autowired
    CategoryJpaRepository categoryJpaRepository;


    @Autowired
    BusinessProductEntityMapper mapper;

    @Autowired
    CatalogBusinessOwnership catalogOwnership;

    @Override
    public List<BusinessProduct> findAll() {
        return repository.findAll()
                .stream()
                .map(mapper::toDomain)
                .filter(p -> catalogOwnership.isVisibleToCaller(p.getBusinessId()))
                .toList();
    }

    @Override
    @Transactional
    public void deleteProductById(Long id) {
        BusinessProductEntity bs = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Business Product not found, id: %d".formatted(id)));
        catalogOwnership.assertCanMutate(bs.getBusinessId());
        bs.setStatus(Status.DELETED.getCode());
        repository.save(bs);
    }

    @Override
    public Optional<BusinessProduct> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain).map(p -> {
            catalogOwnership.assertCanRead(p.getBusinessId());
            return p;
        });
    }

    @Override
    @Transactional
    public BusinessProduct save(BusinessProduct product) {
        product.setBusinessId(catalogOwnership.resolveBusinessIdForCreate(product.getBusinessId()));
        assertUniqueProductName(product.getBusinessId(), product.getName(), null);
        CatalogMrp.validate(product.getMrp(), product.getAmount());
        product.setSearchNames(CatalogSearchNames.clean(product.getSearchNames() == null ? List.of() : product.getSearchNames()));
        if (product.getHsnCode() != null)
            product.setHsnCode(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeHsn(product.getHsnCode()));
        if (product.getTaxClassification() != null)
            product.setTaxClassification(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeClassification(product.getTaxClassification()));
        BusinessProductEntity entity = getBusinessEntity(product);
        return mapper.toDomain(repository.save(entity));
    }

    @Override
    @Transactional
    public BusinessProduct update(BusinessProduct businessProduct) {

        BusinessProductEntity product = repository.findById(businessProduct.getId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "Business Product not found, id: " + businessProduct.getId()
                ));
        catalogOwnership.assertCanMutate(product.getBusinessId());

        if (businessProduct.getName() != null) {
            assertUniqueProductName(product.getBusinessId(), businessProduct.getName(), product.getId());
            product.setName(businessProduct.getName());
        }

        if (businessProduct.getDescription() != null)
            product.setDescription(businessProduct.getDescription());
        if (businessProduct.getSearchNames() != null)
            product.setSearchNames(CatalogSearchNames.clean(businessProduct.getSearchNames()));

        product.setStatus(businessProduct.getStatus());

        if (businessProduct.getAmount() != null)
            product.setAmount(businessProduct.getAmount());
        if (businessProduct.getMrp() != null)
            product.setMrp(businessProduct.getMrp());
        CatalogMrp.validate(product.getMrp(), product.getAmount());
        if (businessProduct.getGstDefaults() != null)
            product.setGstDefaults(businessProduct.getGstDefaults());
        if (businessProduct.getHsnCode() != null)
            product.setHsnCode(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeHsn(businessProduct.getHsnCode()));
        if (businessProduct.getTaxClassification() != null)
            product.setTaxClassification(biz.craftline.server.feature.gstcompliance.domain.GstRules.normalizeClassification(businessProduct.getTaxClassification()));

        if (businessProduct.getCurrency() != null)
            product.setCurrency(businessProduct.getCurrency());

        List<BusinessTypeEntity> businessTypes = resolveBusinessTypes(businessProduct);
        if (!businessTypes.isEmpty()) {
            product.setBusinessTypes(businessTypes);
            product.setBusinessType(businessTypes.get(0));
        }

        List<BrandEntity> brands = resolveBrands(businessProduct);
        if (!brands.isEmpty()) {
            product.setBrands(brands);
            product.setBrand(brands.get(0));
        }

        if (businessProduct.getCategories() != null &&
                !businessProduct.getCategories().isEmpty()) {

            Set<Long> newCategoryIds = businessProduct.getCategories().stream()
                    .map(Category::getId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            Set<Long> existingCategoryIds = product.getCategories().stream()
                    .map(CategoryEntity::getId)
                    .collect(Collectors.toSet());

            if (!existingCategoryIds.equals(newCategoryIds)) {
                product.setCategories(
                        categoryJpaRepository.findAllByIdIn(newCategoryIds)
                );
            }
        } else {
            product.setCategories(new ArrayList<>());
        }

        return mapper.toDomain(repository.save(product));
    }


    private BusinessTypeEntity getBusinessTypeEntity(BusinessType businessType) {
        if (businessType != null && businessType.getId() != null) {
            return businessTypeJpaRepository
                    .findById(businessType.getId())
                    .orElseThrow(() -> new EntityNotFoundException("BusinessType not valid"));
        }
        return null;
    }

    private BrandEntity getBrandEntity(Brand brand) {
        if (brand != null && brand.getId() != null) {
            return brandJpaRepository
                    .findById(brand.getId())
                    .orElseThrow(() -> new RuntimeException("Brand not valid"));
        }
        return null;
    }

    private BusinessProductEntity getBusinessEntity(BusinessProduct product) {
        BusinessProductEntity entity = mapper.toEntity(product);
        entity.setBusinessId(product.getBusinessId());

        List<CategoryEntity> categoryList = getCategoryList(product.getCategories());
        entity.setCategories(categoryList != null ? categoryList : new ArrayList<>());

        List<BusinessTypeEntity> businessTypes = resolveBusinessTypes(product);
        entity.setBusinessTypes(businessTypes);
        entity.setBusinessType(businessTypes.isEmpty() ? null : businessTypes.get(0));
        List<BrandEntity> brands = resolveBrands(product);
        entity.setBrands(brands);
        entity.setBrand(brands.isEmpty() ? null : brands.get(0));
        return entity;
    }

    private List<BusinessTypeEntity> resolveBusinessTypes(BusinessProduct product) {
        List<Long> ids = CatalogTaxonomyIds.resolve(
                product.getBusinessTypes() == null ? null
                        : product.getBusinessTypes().stream().map(BusinessType::getId).toList(),
                product.getBusinessType() != null ? product.getBusinessType().getId() : null);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, BusinessTypeEntity> found = businessTypeJpaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(BusinessTypeEntity::getId, type -> type));
        List<BusinessTypeEntity> resolved = new ArrayList<>();
        for (Long id : ids) {
            BusinessTypeEntity type = found.get(id);
            if (type == null) {
                throw new EntityNotFoundException("BusinessType not valid");
            }
            resolved.add(type);
        }
        return resolved;
    }

    private List<BrandEntity> resolveBrands(BusinessProduct product) {
        List<Long> ids = CatalogTaxonomyIds.resolve(
                product.getBrands() == null ? null
                        : product.getBrands().stream().map(Brand::getId).toList(),
                product.getBrand() != null ? product.getBrand().getId() : null);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, BrandEntity> found = brandJpaRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(BrandEntity::getId, brand -> brand));
        List<BrandEntity> resolved = new ArrayList<>();
        for (Long id : ids) {
            BrandEntity brand = found.get(id);
            if (brand == null) {
                throw new RuntimeException("Brand not valid");
            }
            resolved.add(brand);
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

    @Override
    @Transactional
    public List<BusinessProduct> save(List<BusinessProduct> products) {
        return products.stream().map(this::save).toList();
    }


    @Override
    public List<BusinessProduct> findByBusinessTypeIdAndSearch(Long businessTypeId, String keyword) {
        return repository.findAll().stream()
                .map(mapper::toDomain)
                .filter(p -> catalogOwnership.isVisibleToCaller(p.getBusinessId()))
                .filter(p -> matchesBusinessType(p, businessTypeId))
                .filter(p -> matchesProduct(p, keyword))
                .toList();
    }

    @Override
    public List<BusinessProduct> findBySearch(String keyword) {
        return repository.findAll().stream()
                .map(mapper::toDomain)
                .filter(p -> catalogOwnership.isVisibleToCaller(p.getBusinessId()))
                .filter(p -> matchesProduct(p, keyword))
                .toList();
    }

    private boolean matchesProduct(BusinessProduct product, String keyword) {
        List<String> fields = new ArrayList<>();
        fields.add(product.getName());
        fields.add(product.getDescription());
        fields.addAll(CatalogSearchNames.orEmpty(product.getSearchNames()));
        if (product.getCategories() != null) product.getCategories().forEach(category -> fields.add(category.getName()));
        if (product.getBrands() != null) product.getBrands().forEach(brand -> fields.add(brand.getName()));
        if (product.getBrand() != null) fields.add(product.getBrand().getName());
        return CatalogSearchNames.matches(keyword, fields);
    }

    @Override
    public List<BusinessProduct> findByBusinessTypeId(Long businessTypeId) {
        return repository.findByAssignedBusinessTypeId(businessTypeId).stream()
                .map(mapper::toDomain)
                .filter(p -> catalogOwnership.isVisibleToCaller(p.getBusinessId()))
                .toList();
    }

    private boolean matchesBusinessType(BusinessProduct product, Long businessTypeId) {
        if (product.getBusinessType() == null && (product.getBusinessTypes() == null || product.getBusinessTypes().isEmpty())) {
            return true;
        }
        if (product.getBusinessType() != null && businessTypeId.equals(product.getBusinessType().getId())) {
            return true;
        }
        return product.getBusinessTypes() != null && product.getBusinessTypes().stream()
                .anyMatch(type -> type != null && businessTypeId.equals(type.getId()));
    }

    @Override
    public List<BusinessProduct> findByBusinessId(Long businessId) {
        catalogOwnership.assertCanRead(businessId);
        return repository.findByBusinessId(businessId).stream().map(mapper::toDomain).toList();
    }

    private void assertUniqueProductName(Long businessId, String name, Long excludeId) {
        boolean duplicate;
        if (excludeId == null) {
            duplicate = businessId == null
                    ? repository.existsByBusinessIdIsNullAndNameIgnoreCase(name)
                    : repository.existsByBusinessIdAndNameIgnoreCase(businessId, name);
        } else {
            duplicate = businessId == null
                    ? repository.existsByBusinessIdIsNullAndNameIgnoreCaseAndIdNot(name, excludeId)
                    : repository.existsByBusinessIdAndNameIgnoreCaseAndIdNot(businessId, name, excludeId);
        }
        catalogOwnership.assertUniqueName("Product", name, duplicate);
    }
}

