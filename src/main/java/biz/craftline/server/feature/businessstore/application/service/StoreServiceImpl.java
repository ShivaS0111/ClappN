package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import biz.craftline.server.feature.businessstore.domain.service.StoreService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import biz.craftline.server.util.UserUtil;
import jakarta.persistence.EntityNotFoundException;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@AllArgsConstructor
@Service
public class StoreServiceImpl implements StoreService {

    @Autowired
    StoreEntityMapper storeEntityMapper;

    @Autowired
    StoreRepository storeRepository;

    @Autowired
    BusinessEntityJpaRepository businessRepository;

    @Autowired
    UserService userService;

    @Autowired
    SecurityContextService securityContextService;

    @Autowired
    BusinessActionAuthorization businessAuthorization;

    @Override
    public List<Store> findAll() {
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            // SYSTEM_ADMIN — unrestricted
            return storeRepository.findAll().stream().map(storeEntityMapper::toDomain).collect(Collectors.toList());
        }
        if (accessibleStoreIds.isEmpty()) {
            return List.of();
        }
        return storeRepository.findAllById(accessibleStoreIds).stream()
                .map(storeEntityMapper::toDomain).collect(Collectors.toList());
    }

    @Override
    public List<Store> searchStores(String keyword) {
        List<Store> results = storeRepository.searchStoreByStoreName(keyword).stream()
                .map(storeEntityMapper::toDomain).collect(Collectors.toList());
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            return results; // SYSTEM_ADMIN
        }
        return results.stream()
                .filter(s -> accessibleStoreIds.contains(s.getId()))
                .collect(Collectors.toList());
    }

    @Override
    public List<Store> findStoresByBusiness(long business) {
        securityContextService.validateBusinessAccess(business);
        List<Store> stores = storeRepository.findByBusinessId(business).stream()
                .map(storeEntityMapper::toDomain).collect(Collectors.toList());
        // Further filter by accessible storeIds for business-level users with specific store assignments
        List<Long> accessibleStoreIds = securityContextService.getAccessibleStoreIds();
        if (accessibleStoreIds == null) {
            return stores; // SYSTEM_ADMIN
        }
        return stores.stream()
                .filter(s -> accessibleStoreIds.contains(s.getId()))
                .collect(Collectors.toList());
    }

    @Override
    public Store findStoreById(long storeId) {
        securityContextService.validateStoreAccess(storeId);
        StoreEntity storeEntity = storeRepository.findById(storeId)
                .orElseThrow(() -> new RuntimeException("Store not found: " + storeId));
        return storeEntityMapper.toDomain(storeEntity);
    }

    @Override
    @Transactional
    public void deleteStoreById(Long id) {
        authorizeExistingStore(id, "store.delete");
        storeRepository.deleteStoreById(id);
    }

    @Override
    public Optional<Store> findById(Long id) {
        securityContextService.validateStoreAccess(id);
        return storeRepository.findById(id).map(storeEntityMapper::toDomain);
    }

    @Override
    @Transactional
    public Store save(Store domain) {
        Business requestedBusiness = domain.getBusiness();
        Long requestedBusinessId = requestedBusiness == null ? null : requestedBusiness.getId();
        BusinessEntity owningBusiness;
        if (domain.getId() == null) {
            if (requestedBusinessId == null) {
                throw new IllegalArgumentException("Business ID is required");
            }
            securityContextService.validateBusinessAccess(requestedBusinessId);
            businessAuthorization.require(requestedBusinessId, "store.create");
            owningBusiness = businessRepository.findById(requestedBusinessId)
                    .orElseThrow(() -> new EntityNotFoundException("Business not found: " + requestedBusinessId));
        } else {
            owningBusiness = authorizeExistingStore(domain.getId(), "store.update").getBusiness();
            Long owningBusinessId = owningBusiness == null ? null : owningBusiness.getId();
            if (requestedBusinessId != null && !Objects.equals(requestedBusinessId, owningBusinessId)) {
                throw new IllegalArgumentException("A store's owning business cannot be changed");
            }
        }

        String currentUsername = UserUtil.requireCurrentUsername();
        Long loggedUserId = userService.getUserByEmail(currentUsername)
                .map(User::getId)
                .orElseThrow(() -> new RuntimeException("Authenticated user not found in database"));

        StoreCurrency.code(domain.getCountryCode());
        StoreEntity entity = storeEntityMapper.toEntity(domain, owningBusiness);
        entity.setCreatedBy(loggedUserId);
        if (domain.getId() != null) {
            storeRepository.findById(domain.getId()).ifPresent(existing -> {
                entity.setCreatedBy(existing.getCreatedBy());
                if (domain.getCountryCode() == null) entity.setCountryCode(existing.getCountryCode());
                entity.setGstStateCode(existing.getGstStateCode());
                if (domain.getCustomerMayChooseEmployee() == null) {
                    entity.setCustomerMayChooseEmployee(existing.getCustomerMayChooseEmployee());
                }
                if (domain.getCustomerCancelHours() == null) {
                    entity.setCustomerCancelHours(existing.getCustomerCancelHours());
                }
            });
        }
        StoreEntity storeEntity = storeRepository.save(entity);
        return storeEntityMapper.toDomain(storeEntity);
    }

    private StoreEntity authorizeExistingStore(Long storeId, String permission) {
        securityContextService.validateStoreAccess(storeId);
        StoreEntity store = storeRepository.findById(storeId)
                .orElseThrow(() -> new EntityNotFoundException("Store not found: " + storeId));
        BusinessEntity business = store.getBusiness();
        businessAuthorization.require(business == null ? null : business.getId(), permission);
        return store;
    }
}
