package biz.craftline.server.feature.couponmanagement.domain.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionEvaluator;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionOrderContext;
import biz.craftline.server.feature.ordermanagement.application.service.OrderCatalogPriceResolver;
import biz.craftline.server.feature.couponmanagement.domain.model.Promotion;
import biz.craftline.server.feature.couponmanagement.domain.model.PromotionTarget;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionRequest;
import biz.craftline.server.feature.couponmanagement.api.mapper.PromotionMapper;
import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionTargetEntity;
import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionEntity;
import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionUsageStatsEntity;
import biz.craftline.server.feature.couponmanagement.infra.entity.PromotionRedemptionEntity;
import biz.craftline.server.feature.couponmanagement.infra.repository.PromotionRedemptionRepository;
import biz.craftline.server.feature.couponmanagement.infra.repository.PromotionRepository;
import org.junit.jupiter.api.BeforeEach;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PromotionServiceTest {

    @Mock PromotionRepository promotionRepository;
    @Mock PromotionRedemptionRepository redemptionRepository;
    @Mock StoreRepository storeRepository;
    @Mock SecurityContextService securityContextService;
    @Mock PromotionEvaluator promotionEvaluator;
    @Mock OrderCatalogPriceResolver orderCatalogPriceResolver;
    @Mock EntityManager entityManager;

    @InjectMocks PromotionService promotionService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(promotionService, "entityManager", entityManager);
        lenient().doNothing().when(securityContextService).validateBusinessAccess(anyLong());
        lenient().doNothing().when(securityContextService).validateStoreAccess(anyLong());
        lenient().when(securityContextService.isSystemAdmin()).thenReturn(true);
    }

    @Test
    void previewUsesScopedActorBusinessAndCurrentSellingPrice() {
        StoreEntity store = new StoreEntity();
        BusinessEntity business = new BusinessEntity();
        business.setId(2L);
        store.setBusiness(business);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        when(securityContextService.hasPermission("order.create")).thenReturn(true);
        when(securityContextService.getCurrentUserId()).thenReturn(9L);
        when(orderCatalogPriceResolver.resolvePreviewUnitPrice(eq(1L), any())).thenReturn(Optional.of(575.0));
        PromotionOrderContext.Line line = PromotionOrderContext.Line.builder()
                .itemType(1L).itemId(8L).quantity(2).unitPrice(new BigDecimal("525")).build();
        PromotionOrderContext context = PromotionOrderContext.builder()
                .storeId(1L).businessId(99L).userId(88L).lines(List.of(line)).build();
        promotionService.preview(context);
        assertEquals(2L, context.getBusinessId());
        assertEquals(9L, context.getUserId());
        assertEquals(0, line.getUnitPrice().compareTo(new BigDecimal("575")));
        verify(promotionEvaluator).evaluate(context, true);
    }

    @Test
    void create_persistsUsageStatsAndTargets() {
        Promotion req = new Promotion();
        req.setName("Save 10");
        req.setCode("save10");
        req.setBenefitType("PERCENT_OFF");
        req.setApplicationLevel("LINE");
        req.setBenefitValue(new BigDecimal("10"));
        req.setBusinessId(2L);
        req.setStoreId(1L);
        BusinessEntity business = new BusinessEntity();
        business.setId(2L);
        StoreEntity store = new StoreEntity();
        store.setBusiness(business);
        when(storeRepository.findById(1L)).thenReturn(Optional.of(store));
        PromotionTarget user = new PromotionTarget();
        user.setTargetType("USER");
        user.setTargetId(9L);
        req.setTargets(List.of(user));

        when(promotionRepository.findByBusinessIdAndCodeIgnoreCase(2L, "SAVE10")).thenReturn(Optional.empty());
        when(promotionRepository.save(any(PromotionEntity.class))).thenAnswer(inv -> {
            PromotionEntity e = inv.getArgument(0);
            e.setId(50L);
            return e;
        });

        Promotion created = promotionService.create(req);
        assertEquals(50L, created.getId());
        assertEquals("SAVE10", created.getCode());
        assertEquals(1, created.getTargets().size());
        assertEquals(0L, created.getRedemptionCount());

        ArgumentCaptor<PromotionEntity> cap = ArgumentCaptor.forClass(PromotionEntity.class);
        verify(promotionRepository).save(cap.capture());
        assertNotNull(cap.getValue().getUsageStats());
        assertEquals("ACTIVE".equals(cap.getValue().getStatus()) || "DRAFT".equals(cap.getValue().getStatus()), true);
    }

    @Test
    void create_rejectsDuplicateCode() {
        Promotion req = new Promotion();
        req.setName("Dup");
        req.setCode("SAVE10");
        req.setBenefitType("FIXED_OFF");
        req.setApplicationLevel("CART");
        req.setBenefitValue(BigDecimal.TEN);
        req.setBusinessId(2L);
        when(promotionRepository.findByBusinessIdAndCodeIgnoreCase(2L, "SAVE10"))
                .thenReturn(Optional.of(PromotionEntity.builder().id(1L).build()));
        assertThrows(IllegalArgumentException.class, () -> promotionService.create(req));
    }

    @Test
    void redeem_incrementsUsage() {
        PromotionEntity entity = PromotionEntity.builder()
                .id(7L)
                .name("P")
                .benefitType("FIXED_OFF")
                .applicationLevel("CART")
                .benefitValue(BigDecimal.TEN)
                .businessId(2L)
                .status("ACTIVE")
                .targets(new ArrayList<>())
                .build();
        PromotionUsageStatsEntity stats = PromotionUsageStatsEntity.builder()
                .promotion(entity)
                .redemptionCount(1L)
                .totalDiscountGiven(new BigDecimal("10"))
                .build();
        entity.setUsageStats(stats);
        when(promotionRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(entity));
        when(promotionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(redemptionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        promotionService.redeem(Map.of(7L, new BigDecimal("25")), 100L, 9L, 1L);

        assertEquals(2L, stats.getRedemptionCount());
        assertEquals(0, new BigDecimal("35").compareTo(stats.getTotalDiscountGiven()));
        verify(redemptionRepository).save(any());
    }

    @Test
    void reverseRedemptionRestoresUsageAndRetainsHistory() {
        PromotionEntity entity = PromotionEntity.builder().id(7L).build();
        PromotionUsageStatsEntity stats = PromotionUsageStatsEntity.builder().promotion(entity)
                .redemptionCount(2L).totalDiscountGiven(new BigDecimal("35")).build();
        entity.setUsageStats(stats);
        PromotionRedemptionEntity redemption = PromotionRedemptionEntity.builder()
                .id(1L).promotionId(7L).orderId(100L).discountAmount(new BigDecimal("25")).build();
        when(promotionRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(entity));
        when(redemptionRepository.findByOrderIdAndReversedAtIsNull(100L))
                .thenReturn(List.of(redemption), List.of());
        promotionService.reverseRedemptions(100L);
        promotionService.reverseRedemptions(100L);
        assertNotNull(redemption.getReversedAt());
        assertEquals(1L, stats.getRedemptionCount());
        assertEquals(0, new BigDecimal("10").compareTo(stats.getTotalDiscountGiven()));
        verify(redemptionRepository, times(1)).save(redemption);
    }

    @Test
    void setStatus_activate() {
        PromotionEntity entity = PromotionEntity.builder()
                .id(3L)
                .name("P")
                .benefitType("PERCENT_OFF")
                .applicationLevel("LINE")
                .benefitValue(BigDecimal.TEN)
                .businessId(2L)
                .status("DRAFT")
                .targets(new ArrayList<>())
                .usageStats(PromotionUsageStatsEntity.builder().redemptionCount(0L).totalDiscountGiven(BigDecimal.ZERO).build())
                .build();
        entity.getUsageStats().setPromotion(entity);
        when(promotionRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(entity));
        when(promotionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Promotion updated = promotionService.setStatus(3L, "ACTIVE");
        assertEquals("ACTIVE", updated.getStatus());
    }

    @Test
    void partialEditPreservesTargetsAndValidatesEffectiveBenefitType() {
        PromotionEntity entity = PromotionEntity.builder().id(3L).name("Targeted coupon")
                .benefitType("PERCENT_OFF").applicationLevel("LINE").benefitValue(BigDecimal.TEN)
                .businessId(2L).status("DRAFT").build();
        entity.getTargets().add(PromotionTargetEntity.builder().promotion(entity).targetType("PRODUCT").targetId(8L).build());
        when(promotionRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(entity));
        when(promotionRepository.save(entity)).thenReturn(entity);

        PromotionRequest request = new PromotionRequest();
        request.setName("Edited coupon");
        Promotion edited = promotionService.update(3L, PromotionMapper.toDomain(request));
        assertEquals("Edited coupon", edited.getName());
        assertEquals(8L, edited.getTargets().get(0).getTargetId());

        request.setBenefitValue(new BigDecimal("101"));
        assertThrows(IllegalArgumentException.class, () -> promotionService.update(3L, PromotionMapper.toDomain(request)));
    }
}
