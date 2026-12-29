package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import biz.craftline.server.feature.capability.StoreCapabilitySetup;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.StoreEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StoreServiceImplTest {
    @Mock
    private StoreRepository storeRepository;
    @Mock
    private StoreEntityMapper storeEntityMapper;
    @Mock
    private BusinessEntityJpaRepository businessRepository;
    @Mock
    private SecurityContextService securityContextService;
    @Mock private BusinessActionAuthorization businessAuthorization;
    @Mock private UserService userService;
    @Mock private StoreCapabilitySetup storeCapabilitySetup;
    @InjectMocks
    private StoreServiceImpl service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(securityContextService.getAccessibleStoreIds()).thenReturn(null); // unrestricted (SYSTEM_ADMIN)
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createRequiresAnExistingBusiness() {
        assertThrows(IllegalArgumentException.class, () -> service.save(Store.builder().build()));

        Store store = Store.builder().business(Business.builder().id(10L).build()).build();
        assertThrows(EntityNotFoundException.class, () -> service.save(store));
        verify(businessAuthorization).require(10L, "store.create");
        verifyNoInteractions(storeRepository);
    }

    @Test
    void createBindsTheAuthorizedBusinessFromTheDatabase() {
        BusinessEntity business = BusinessEntity.builder().id(10L).build();
        when(businessRepository.findById(10L)).thenReturn(Optional.of(business));
        Store store = Store.builder()
                .business(Business.builder().id(10L).build())
                .storeName("Main")
                .address("12 Lake Road")
                .area("Karmanghat")
                .city("Hyderabad")
                .state("Telangana")
                .countryCode("IN")
                .offerProducts(true)
                .offerServices(false)
                .offerPackages(false)
                .build();
        StoreEntity mapped = stubAuthorizedSave(store, business);
        when(storeRepository.saveAndFlush(mapped)).thenReturn(StoreEntity.builder().id(44L).business(business).build());
        when(storeEntityMapper.toDomain(any())).thenReturn(store);

        assertSame(store, service.save(store));
        assertSame(business, mapped.getBusiness());
        verify(businessAuthorization).require(10L, "store.create");
    }

    @Test
    void updatePreservesStoredOwnershipWhenBusinessIsOmitted() {
        BusinessEntity business = BusinessEntity.builder().id(10L).build();
        when(storeRepository.findById(1L)).thenReturn(Optional.of(StoreEntity.builder().business(business).createdBy(77L).build()));
        Store update = Store.builder().id(1L).storeName("Updated").build();
        StoreEntity mapped = stubAuthorizedSave(update, business);

        assertSame(update, service.save(update));
        assertEquals(77L, mapped.getCreatedBy());
        assertSame(business, mapped.getBusiness());
        verify(businessAuthorization).require(10L, "store.update");
        verifyNoInteractions(businessRepository);
    }

    @Test
    void updateRejectsChangesToTheStoredBusiness() {
        StoreEntity existing = StoreEntity.builder().business(BusinessEntity.builder().id(10L).build()).build();
        when(storeRepository.findById(1L)).thenReturn(Optional.of(existing));
        Store update = Store.builder().id(1L).business(Business.builder().id(20L).build()).build();

        assertThrows(IllegalArgumentException.class, () -> service.save(update));
        verify(businessAuthorization).require(10L, "store.update");
        verify(storeRepository, never()).saveAndFlush(any());
    }

    @Test
    void deleteRequiresDeletePermissionInTheStoresBusiness() {
        StoreEntity existing = StoreEntity.builder().business(BusinessEntity.builder().id(10L).build()).build();
        when(storeRepository.findById(1L)).thenReturn(Optional.of(existing));
        doThrow(new AccessDeniedException("Denied")).when(businessAuthorization).require(10L, "store.delete");

        assertThrows(AccessDeniedException.class, () -> service.deleteStoreById(1L));
        verify(storeRepository, never()).deleteStoreById(1L);
    }

    private StoreEntity stubAuthorizedSave(Store store, BusinessEntity owningBusiness) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("owner@example.test", null, List.of()));
        User owner = new User();
        owner.setId(5L);
        when(userService.getUserByEmail("owner@example.test")).thenReturn(Optional.of(owner));
        StoreEntity mapped = StoreEntity.builder().business(owningBusiness).build();
        when(storeEntityMapper.toEntity(store, owningBusiness)).thenReturn(mapped);
        when(storeRepository.saveAndFlush(mapped)).thenReturn(mapped);
        when(storeEntityMapper.toDomain(mapped)).thenReturn(store);
        when(storeCapabilitySetup.overrides(any())).thenReturn(java.util.Map.of());
        return mapped;
    }

    @Test
    void findAll_ReturnsStoreList() {
        StoreEntity entity1 = new StoreEntity();
        StoreEntity entity2 = new StoreEntity();
        Store store1 = Store.builder().id(1L).storeName("A").build();
        Store store2 = Store.builder().id(2L).storeName("B").build();
        when(storeRepository.findAll()).thenReturn(Arrays.asList(entity1, entity2));
        when(storeEntityMapper.toDomain(entity1)).thenReturn(store1);
        when(storeEntityMapper.toDomain(entity2)).thenReturn(store2);
        List<Store> result = service.findAll();
        result.sort((a, b) -> Long.compare(a.getId(), b.getId()));
        assertEquals(2, result.size());
        //assertEquals(store1, result.get(0));
        //assertEquals(store2, result.get(1));
    }

    @Test
    void searchStores_ReturnsStoreList() {
        String keyword = "test";
        StoreEntity entity = new StoreEntity();
        Store store = Store.builder().id(1L).storeName("Test Store").build();
        when(storeRepository.searchStoreByStoreName(keyword)).thenReturn(Arrays.asList(entity));
        when(storeEntityMapper.toDomain(entity)).thenReturn(store);
        List<Store> result = service.searchStores(keyword);
        assertEquals(1, result.size());
        assertEquals(store, result.get(0));
    }

    @Test
    void findStoresByBusiness_ReturnsStoreList() {
        long businessId = 1L;
        StoreEntity entity = new StoreEntity();
        Store store = Store.builder().id(1L).storeName("Store").build();
        when(storeRepository.findByBusinessId(businessId)).thenReturn(Arrays.asList(entity));
        when(storeEntityMapper.toDomain(entity)).thenReturn(store);
        List<Store> result = service.findStoresByBusiness(businessId);
        assertEquals(1, result.size());
        assertEquals(store, result.get(0));
    }


    @Test
    void findById_ReturnsStore() {
        Long id = 1L;
        StoreEntity entity = new StoreEntity();
        Store store = Store.builder().id(id).storeName("A").build();
        when(storeRepository.findById(id)).thenReturn(Optional.of(entity));
        when(storeEntityMapper.toDomain(entity)).thenReturn(store);
        Optional<Store> result = service.findById(id);
        assertTrue(result.isPresent());
        assertEquals(store, result.get());
    }
}
