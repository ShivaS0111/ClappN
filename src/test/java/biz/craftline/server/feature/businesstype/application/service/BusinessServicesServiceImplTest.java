package biz.craftline.server.feature.businesstype.application.service;

import biz.craftline.server.enums.Status;
import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.infra.entity.BrandEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BrandJpaRepository;
import biz.craftline.server.feature.businesstype.domain.model.BusinessService;
import biz.craftline.server.feature.businesstype.domain.model.BusinessType;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessTypeEntity;
import biz.craftline.server.feature.businesstype.infra.entity.CategoryEntity;
import biz.craftline.server.feature.businesstype.infra.mapper.BusinessServiceEntityMapper;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessTypeJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.CategoryJpaRepository;
import jakarta.persistence.EntityNotFoundException;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;
import biz.craftline.server.feature.businesstype.infra.mapper.BusinessTypeEntityMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BusinessServicesServiceImplTest {

    @Mock private BrandJpaRepository brands;
    @Mock private BusinessServicesJpaRepository repository;
    @Mock private BusinessTypeJpaRepository businessTypeJpaRepository;
    @Mock private BusinessServiceEntityMapper mapper;
    @Mock private CategoryJpaRepository categoryJpaRepository;
    @Mock private CatalogBusinessOwnership catalogOwnership;

    @InjectMocks
    private BusinessServicesServiceImpl service;

    @BeforeEach
    void stubOwnership() {
        when(catalogOwnership.isVisibleToCaller(any())).thenReturn(true);
        when(catalogOwnership.resolveBusinessIdForCreate(any())).thenAnswer(inv -> inv.getArgument(0));
        doNothing().when(catalogOwnership).assertCanRead(any());
        doNothing().when(catalogOwnership).assertCanMutate(any());
    }

    @Test
    void updatePersistsDurationIncludingZeroAndPreservesItWhenOmitted() {
        BusinessServiceEntity stored = new BusinessServiceEntity();
        stored.setDuration(30L);
        when(repository.findById(1L)).thenReturn(Optional.of(stored));
        when(repository.save(stored)).thenReturn(stored);
        when(mapper.toDomain(stored)).thenAnswer(call ->
                BusinessService.builder().id(1L).duration(stored.getDuration()).build());

        BusinessService edited = service.update(BusinessService.builder().id(1L).status(1).duration(45L).build());
        assertEquals(45L, edited.getDuration());
        assertEquals(45L, service.update(BusinessService.builder().id(1L).status(1).description("New").build()).getDuration());
        assertEquals(0L, service.update(BusinessService.builder().id(1L).status(1).duration(0L).build()).getDuration());
        verify(repository, times(3)).save(stored);
    }

    @Test
    void durationSurvivesReloadFromDatabase() {
        Configuration config = new Configuration()
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:duration;MODE=MySQL")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .addAnnotatedClass(BusinessServiceEntity.class)
                .addAnnotatedClass(BusinessTypeEntity.class)
                .addAnnotatedClass(BrandEntity.class)
                .addAnnotatedClass(CategoryEntity.class);
        try (var factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var repo = new JpaRepositoryFactory(session).getRepository(BusinessServicesJpaRepository.class);
            var entityMapper = new BusinessServiceEntityMapper();
            ReflectionTestUtils.setField(entityMapper, "mapper", new BusinessTypeEntityMapper());
            var services = new BusinessServicesServiceImpl(repo, businessTypeJpaRepository, brands,
                    entityMapper, categoryJpaRepository, catalogOwnership);
            var tx = session.beginTransaction();
            var type = new BusinessTypeEntity();
            type.setBusinessName("Salon");
            session.persist(type);
            var row = new BusinessServiceEntity();
            row.setBusinessType(type);
            row.setServiceName("Haircut");
            row.setBusinessId(1L);
            session.persist(row);
            tx.commit();
            session.clear();

            tx = session.beginTransaction();
            services.update(BusinessService.builder().id(row.getId()).status(1).duration(45L).build());
            tx.commit();
            session.clear();
            assertEquals(45L, services.findById(row.getId()).orElseThrow().getDuration());
        }
    }

    @Test
    void findAll() {
        when(repository.findAll()).thenReturn(List.of(new BusinessServiceEntity()));
        when(mapper.toDomain(any())).thenReturn(BusinessService.builder().id(1L).build());
        assertEquals(1, service.findAll().size());
    }

    @Test
    void findById() {
        BusinessServiceEntity entity = new BusinessServiceEntity();
        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(mapper.toDomain(entity)).thenReturn(BusinessService.builder().id(1L).build());
        assertTrue(service.findById(1L).isPresent());
    }

    @Test
    void deleteServiceById_softDeletes() {
        BusinessServiceEntity entity = new BusinessServiceEntity();
        when(repository.findById(1L)).thenReturn(Optional.of(entity));
        when(repository.save(entity)).thenReturn(entity);
        service.deleteServiceById(1L);
        assertEquals(Status.DELETED.getCode(), entity.getStatus());
    }

    @Test
    void deleteServiceById_notFound() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.deleteServiceById(1L));
    }

    @Test
    void save_requiresBusinessType() {
        BusinessService bs = BusinessService.builder().serviceName("Cut").build();
        when(mapper.toEntity(bs)).thenReturn(new BusinessServiceEntity());
        assertThrows(IllegalArgumentException.class, () -> service.save(bs));
    }

    @Test
    void save_success() {
        BusinessService bs = BusinessService.builder()
                .serviceName("Cut")
                .businessType(BusinessType.builder().id(2L).build())
                .build();
        BusinessServiceEntity entity = new BusinessServiceEntity();
        BusinessTypeEntity type = new BusinessTypeEntity();
        type.setId(2L);
        when(mapper.toEntity(bs)).thenReturn(entity);
        when(businessTypeJpaRepository.findById(2L)).thenReturn(Optional.of(type));
        when(repository.save(entity)).thenReturn(entity);
        when(mapper.toDomain(entity)).thenReturn(BusinessService.builder().id(9L).build());

        assertEquals(9L, service.save(bs).getId());
    }

    @Test
    void save_businessTypeMissing_throws() {
        BusinessService bs = BusinessService.builder()
                .serviceName("Cut")
                .businessType(BusinessType.builder().id(2L).build())
                .build();
        when(mapper.toEntity(bs)).thenReturn(new BusinessServiceEntity());
        when(businessTypeJpaRepository.findById(2L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> service.save(bs));
    }

    @Test
    void updatesBrandsAndDistinguishesLegacyFromExplicitClear() {
        BusinessServiceEntity existing = new BusinessServiceEntity();
        existing.setId(1L);
        existing.setCategories(new ArrayList<>());
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
        when(brands.findAllById(List.of(3L, 4L))).thenReturn(List.of(new BrandEntity(), new BrandEntity()));
        BusinessService request = BusinessService.builder().id(1L).serviceName("New").status(1).amount(5f)
                .brands(List.of(Brand.builder().id(3L).build(), Brand.builder().id(4L).build())).build();
        service.update(request);
        assertEquals(2, existing.getBrands().size());
        request.setBrands(null);
        service.update(request);
        assertEquals(2, existing.getBrands().size());
        request.setBrands(List.of());
        service.update(request);
        assertTrue(existing.getBrands().isEmpty());
    }

    @Test
    void update_success() {
        BusinessServiceEntity existing = new BusinessServiceEntity();
        existing.setId(1L);
        existing.setCategories(new ArrayList<>());
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);
        when(mapper.toDomain(existing)).thenReturn(BusinessService.builder().id(1L).serviceName("New").build());

        BusinessService result = service.update(BusinessService.builder()
                .id(1L).serviceName("New").description("d").status(1).amount(5f).currency(1L).build());
        assertEquals("New", result.getServiceName());
    }

    @Test
    void update_notFound() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.update(BusinessService.builder().id(1L).build()));
    }

    @Test
    void update_categoriesAndType() {
        BusinessServiceEntity existing = new BusinessServiceEntity();
        existing.setId(1L);
        existing.setCategories(new ArrayList<>());
        BusinessTypeEntity old = new BusinessTypeEntity();
        old.setId(1L);
        existing.setBusinessType(old);

        BusinessTypeEntity neu = new BusinessTypeEntity();
        neu.setId(2L);
        CategoryEntity cat = new CategoryEntity();
        cat.setId(4L);

        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(businessTypeJpaRepository.findById(2L)).thenReturn(Optional.of(neu));
        when(categoryJpaRepository.findAllByIdIn(Set.of(4L))).thenReturn(List.of(cat));
        when(repository.save(existing)).thenReturn(existing);
        when(mapper.toDomain(existing)).thenReturn(BusinessService.builder().id(1L).build());

        service.update(BusinessService.builder()
                .id(1L)
                .status(1)
                .businessType(BusinessType.builder().id(2L).build())
                .categories(List.of(Category.builder().id(4L).build()))
                .build());
        assertEquals(2L, existing.getBusinessType().getId());
    }

    @Test
    void searchAndFindHelpers() {
        when(repository.searchByKeywordAndBusinessType("k", 1L)).thenReturn(List.of(new BusinessServiceEntity()));
        when(repository.findAll()).thenReturn(List.of(new BusinessServiceEntity()));
        when(repository.findByAssignedBusinessTypeId(1L)).thenReturn(List.of(new BusinessServiceEntity()));
        when(mapper.toDomain(any())).thenReturn(BusinessService.builder().id(1L).build());

        assertEquals(1, service.searchByKeywordAndBusinessType(1L, "k").size());
        assertEquals(1, service.findBySearch("k").size());
        assertEquals(1, service.findByBusinessTypeId(1L).size());
    }
}
