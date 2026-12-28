package biz.craftline.server.feature.gstcompliance.application;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedProductEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreOfferedServiceEntity;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ProductsOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.ServicesOfferedByStoreRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreOfferedPackageRepository;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.entity.StoreSubscriptionPackageServiceEntity;
import biz.craftline.server.feature.subscriptionmanagement.infra.repository.StoreSubscriptionPackageRepository;
import biz.craftline.server.feature.businessstore.infra.repository.StoreRepository;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessProductEntity;
import biz.craftline.server.feature.businesstype.infra.entity.BusinessServiceEntity;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessProductJpaRepository;
import biz.craftline.server.feature.businesstype.infra.repository.BusinessServicesJpaRepository;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionPreviewRequest;
import biz.craftline.server.feature.gstcompliance.api.dto.BusinessGstConfigDTO;
import biz.craftline.server.feature.gstcompliance.api.dto.PlatformGstConfigDTO;
import biz.craftline.server.feature.gstcompliance.domain.GstRules;
import biz.craftline.server.feature.gstcompliance.infra.entity.PlatformGstConfigEntity;
import biz.craftline.server.feature.gstcompliance.infra.repository.PlatformGstConfigRepository;
import biz.craftline.server.feature.ordermanagement.application.service.CheckoutGst;
import biz.craftline.server.feature.ordermanagement.domain.model.OrderItem;
import biz.craftline.server.feature.ordermanagement.infra.entity.OrderEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GstComplianceService {
    private static final long ORDER_TYPE_PRODUCT = 1L;
    private static final long ORDER_TYPE_SERVICE = 3L;
    private static final long ORDER_TYPE_PACKAGE = 4L;
    private static final long ORDER_TYPE_SUBSCRIPTION = 5L;

    private final PlatformGstConfigRepository platformRepository;
    private final BusinessEntityJpaRepository businessRepository;
    private final StoreRepository storeRepository;
    private final ProductsOfferedByStoreRepository productsOfferedByStoreRepository;
    private final ServicesOfferedByStoreRepository servicesOfferedByStoreRepository;
    private final StoreOfferedPackageRepository storeOfferedPackageRepository;
    private final StoreSubscriptionPackageRepository storeSubscriptionPackageRepository;
    private final BusinessProductJpaRepository businessProductJpaRepository;
    private final BusinessServicesJpaRepository businessServicesJpaRepository;
    private final SecurityContextService securityContextService;
    private final BusinessActionAuthorization businessAuthorization;

    public PlatformGstConfigDTO platformConfig() {
        return toPlatformDto(loadPlatform());
    }

    @Transactional
    public PlatformGstConfigDTO savePlatform(PlatformGstConfigDTO request) {
        businessAuthorization.requirePlatformAdmin();
        PlatformGstConfigEntity entity = loadPlatform();
        entity.setOperatorLegalName(blankToNull(request.getOperatorLegalName()));
        entity.setOperatorGstin(GstRules.normalizeGstin(request.getOperatorGstin()));
        entity.setOperatorStateCode(GstRules.normalizeState(request.getOperatorStateCode()));
        entity.setCollectsConsideration(request.isCollectsConsideration());
        entity.setTcsEnabled(request.isTcsEnabled());
        BigDecimal rate = request.getTcsRate() == null ? BigDecimal.ONE : request.getTcsRate();
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("TCS rate cannot exceed 1%");
        }
        entity.setTcsRate(rate);
        entity.setUpdatedAt(LocalDateTime.now());
        return toPlatformDto(platformRepository.save(entity));
    }

    public BusinessGstConfigDTO businessConfig(Long businessId, Long storeId) {
        securityContextService.validateBusinessAccess(businessId);
        businessAuthorization.requireAny(businessId, "business.read", "tax.reports");
        BusinessEntity business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Business not found"));
        BusinessGstConfigDTO dto = toBusinessDto(business);
        if (storeId != null) {
            StoreEntity store = storeRepository.findById(storeId)
                    .orElseThrow(() -> new IllegalArgumentException("Store not found"));
            if (store.getBusiness() == null || !businessId.equals(store.getBusiness().getId())) {
                throw new IllegalArgumentException("Store does not belong to this business");
            }
            dto.setStoreId(storeId);
            dto.setStoreStateCode(store.getGstStateCode());
        }
        return dto;
    }

    @Transactional
    public BusinessGstConfigDTO saveBusiness(Long businessId, BusinessGstConfigDTO request) {
        securityContextService.validateBusinessAccess(businessId);
        businessAuthorization.requireAny(businessId, "tax.manage", "business.update");
        BusinessEntity business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Business not found"));
        String taxpayerType = GstRules.normalizeTaxpayerType(request.getTaxpayerType());
        String gstin = GstRules.normalizeGstin(request.getGstin());
        String state = GstRules.normalizeState(request.getGstStateCode());
        if (gstin != null && state != null && !gstin.startsWith(state)) {
            throw new IllegalArgumentException("GSTIN state code must match the registered state");
        }
        if (GstRules.REGULAR.equals(taxpayerType) && gstin == null) {
            throw new IllegalArgumentException("A regular taxpayer needs a GSTIN");
        }
        if (GstRules.COMPOSITION.equals(taxpayerType) && gstin == null) {
            throw new IllegalArgumentException("A composition taxpayer needs a GSTIN");
        }
        if (GstRules.UNREGISTERED.equals(taxpayerType)
                && (request.getEnrolmentNumber() == null || request.getEnrolmentNumber().isBlank())) {
            throw new IllegalArgumentException("An unregistered seller needs a GST enrolment number");
        }
        StoreEntity store = null;
        if (request.getStoreId() != null) {
            store = storeRepository.findById(request.getStoreId())
                    .orElseThrow(() -> new IllegalArgumentException("Store not found"));
            if (store.getBusiness() == null || !businessId.equals(store.getBusiness().getId())) {
                throw new IllegalArgumentException("Store does not belong to this business");
            }
        }
        business.setTaxpayerType(taxpayerType);
        business.setGstin(gstin);
        business.setGstStateCode(state != null ? state : (gstin == null ? null : gstin.substring(0, 2)));
        business.setEnrolmentNumber(blankToNull(request.getEnrolmentNumber()));
        business.setPan(blankToNull(request.getPan()) == null ? null : request.getPan().trim().toUpperCase());
        businessRepository.save(business);
        if (store != null) {
            store.setGstStateCode(GstRules.normalizeState(request.getStoreStateCode()));
            storeRepository.save(store);
        }
        return businessConfig(businessId, request.getStoreId());
    }

    public SellerContext sellerContext(Long storeId) {
        StoreEntity store = storeRepository.findById(storeId)
                .orElseThrow(() -> new IllegalArgumentException("Store not found: " + storeId));
        BusinessEntity business = store.getBusiness();
        if (business == null) {
            throw new IllegalStateException("Store has no owning business");
        }
        String sellerState = firstState(store.getGstStateCode(), business.getGstStateCode());
        String placeOfSupply = sellerState;
        String supplyType = GstRules.supplyType(sellerState, placeOfSupply);
        if ((GstRules.COMPOSITION.equals(business.getTaxpayerType())
                || GstRules.UNREGISTERED.equals(business.getTaxpayerType()))
                && GstRules.INTER.equals(supplyType)) {
            throw new IllegalArgumentException("Composition and unregistered sellers can make only intra-state supplies");
        }
        return new SellerContext(business, store, sellerState, placeOfSupply, supplyType, loadPlatform());
    }

    public void normalizeOrderItems(Long storeId, List<OrderItem> items) {
        SellerContext seller = sellerContext(storeId);
        for (OrderItem item : items) {
            LineTax tax = lineTax(storeId, item.getItemType(), item.getItemIId());
            item.setHsnSac(tax.hsnSac());
            item.setTaxClassification(tax.classification());
            GstRules.AdjustedGst adjusted = GstRules.applySupplyTax(
                    seller.business().getTaxpayerType(), tax.classification(), seller.supplyType(),
                    item.getGstMode(), item.getGstPercentage(), item.getCgstPercentage(), item.getSgstPercentage());
            if (GstRules.REGULAR.equals(seller.business().getTaxpayerType())
                    && seller.business().getGstin() == null
                    && adjusted.mode() != null && !"NONE".equals(adjusted.mode())) {
                throw new IllegalArgumentException("Configure the seller GSTIN before charging GST");
            }
            item.setGstMode(adjusted.mode());
            item.setGstPercentage(adjusted.rate());
            item.setCgstPercentage(adjusted.cgst());
            item.setSgstPercentage(adjusted.sgst());
        }
    }

    public void normalizePreview(Long storeId, List<PromotionPreviewRequest.PreviewLine> items) {
        SellerContext seller = sellerContext(storeId);
        for (PromotionPreviewRequest.PreviewLine item : items) {
            LineTax tax = lineTax(storeId, item.getItemType(), item.getItemId());
            GstRules.AdjustedGst adjusted = GstRules.applySupplyTax(
                    seller.business().getTaxpayerType(), tax.classification(), seller.supplyType(),
                    item.getGstMode(), item.getGstPercentage(), item.getCgstPercentage(), item.getSgstPercentage());
            if (GstRules.REGULAR.equals(seller.business().getTaxpayerType())
                    && seller.business().getGstin() == null
                    && adjusted.mode() != null && !"NONE".equals(adjusted.mode())) {
                throw new IllegalArgumentException("Configure the seller GSTIN before charging GST");
            }
            item.setGstMode(adjusted.mode());
            item.setGstPercentage(adjusted.rate());
            item.setCgstPercentage(adjusted.cgst());
            item.setSgstPercentage(adjusted.sgst());
        }
    }

    public Settlement settle(Long storeId, List<OrderItem> items, CheckoutGst.Result gst,
                             List<BigDecimal> lineDiscounts, BigDecimal payable) {
        SellerContext seller = sellerContext(storeId);
        BigDecimal taxable = BigDecimal.ZERO;
        BigDecimal tcsBase = BigDecimal.ZERO;
        List<BigDecimal> discounts = lineDiscounts == null ? List.of() : lineDiscounts;
        for (int i = 0; i < items.size(); i++) {
            OrderItem item = items.get(i);
            BigDecimal gross = BigDecimal.valueOf(item.getPrice()).multiply(BigDecimal.valueOf(item.getQuantity()));
            BigDecimal discount = i < discounts.size() ? discounts.get(i) : BigDecimal.ZERO;
            BigDecimal share = gst.billShares().get(i);
            BigDecimal net = gross.subtract(discount).subtract(share).max(BigDecimal.ZERO);
            BigDecimal lineTaxable = GstRules.taxableSupply(item.getTaxClassification())
                    ? GstRules.taxableValue(net, gst.lineAmounts().get(i), item.getGstMode())
                    : BigDecimal.ZERO;
            taxable = taxable.add(lineTaxable);
            boolean goods = isGoodsLine(item);
            if (GstRules.tcsApplies(seller.platform().isTcsEnabled(), seller.platform().isCollectsConsideration(),
                    seller.business().getTaxpayerType(), item.getTaxClassification(), goods, seller.supplyType())) {
                tcsBase = tcsBase.add(lineTaxable);
            }
        }
        taxable = taxable.setScale(2, RoundingMode.HALF_UP);
        tcsBase = tcsBase.setScale(2, RoundingMode.HALF_UP);
        GstRules.TcsSplit split = tcsBase.signum() > 0
                ? GstRules.tcs(tcsBase, seller.platform().getTcsRate(), seller.supplyType())
                : new GstRules.TcsSplit(BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2),
                BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2));
        BigDecimal settlement = payable.subtract(split.amount()).setScale(2, RoundingMode.HALF_UP);
        return new Settlement(seller, taxable, split, settlement);
    }

    public void applySettlement(OrderEntity order, Settlement settlement) {
        order.setSellerGstin(settlement.seller().business().getGstin());
        order.setSellerTaxpayerType(settlement.seller().business().getTaxpayerType());
        order.setSellerStateCode(settlement.seller().sellerState());
        order.setPlaceOfSupplyState(settlement.seller().placeOfSupply());
        order.setSupplyType(settlement.seller().supplyType());
        order.setInvoiceKind(GstRules.invoiceKind(settlement.seller().business().getTaxpayerType()));
        order.setTaxableValue(settlement.taxableValue());
        order.setTcsAmount(settlement.tcs().amount());
        order.setTcsCgst(settlement.tcs().cgst());
        order.setTcsSgst(settlement.tcs().sgst());
        order.setTcsIgst(settlement.tcs().igst());
        order.setSellerSettlement(settlement.sellerSettlement());
    }

    private LineTax lineTax(Long storeId, Long itemType, Long itemId) {
        if (itemId == null) return new LineTax(null, GstRules.TAXABLE);
        if (itemType == null || itemType == ORDER_TYPE_PRODUCT) {
            StoreOfferedProductEntity offering = productsOfferedByStoreRepository.findById(itemId)
                    .filter(o -> storeId.equals(o.getStoreId()))
                    .or(() -> productsOfferedByStoreRepository.findByStoreIdAndBusinessProductId(storeId, itemId))
                    .orElse(null);
            if (offering == null || offering.getBusinessProductId() == null) {
                return new LineTax(null, GstRules.TAXABLE);
            }
            BusinessProductEntity product = businessProductJpaRepository.findById(offering.getBusinessProductId()).orElse(null);
            if (product == null) return new LineTax(null, GstRules.TAXABLE);
            return new LineTax(product.getHsnCode(), GstRules.normalizeClassification(product.getTaxClassification()));
        }
        if (itemType == ORDER_TYPE_SERVICE) {
            StoreOfferedServiceEntity offering = servicesOfferedByStoreRepository.findById(itemId)
                    .filter(o -> storeId.equals(o.getStoreId()))
                    .or(() -> servicesOfferedByStoreRepository.findByStoreIdAndBusinessServiceId(storeId, itemId))
                    .orElse(null);
            if (offering == null || offering.getBusinessServiceId() == null) {
                return new LineTax(null, GstRules.TAXABLE);
            }
            BusinessServiceEntity service = businessServicesJpaRepository.findById(offering.getBusinessServiceId()).orElse(null);
            if (service == null) return new LineTax(null, GstRules.TAXABLE);
            return new LineTax(service.getSacCode(), GstRules.normalizeClassification(service.getTaxClassification()));
        }
        if (itemType == ORDER_TYPE_SUBSCRIPTION) {
            StoreSubscriptionPackageEntity pkg = storeSubscriptionPackageRepository.findById(itemId).orElse(null);
            if (pkg == null || !storeId.equals(pkg.getStoreId()) || pkg.getServices() == null || pkg.getServices().isEmpty()) {
                return new LineTax(null, GstRules.TAXABLE);
            }
            StoreSubscriptionPackageServiceEntity first = pkg.getServices().get(0);
            return lineTax(storeId, ORDER_TYPE_SERVICE, first.getStoreServiceId());
        }
        return new LineTax(null, GstRules.TAXABLE);
    }

    private boolean isGoodsLine(OrderItem item) {
        Long itemType = item.getItemType();
        if (itemType == null || itemType == ORDER_TYPE_PRODUCT) {
            return true;
        }
        if (itemType != ORDER_TYPE_PACKAGE || item.getItemIId() == null) {
            return false;
        }
        return storeOfferedPackageRepository.findById(item.getItemIId())
                .map(pkg -> pkg.getItems() != null && pkg.getItems().stream()
                        .anyMatch(component -> "PRODUCT".equals(component.getItemType())))
                .orElse(false);
    }

    private PlatformGstConfigEntity loadPlatform() {
        return platformRepository.findById(1L).orElseGet(() -> {
            PlatformGstConfigEntity created = new PlatformGstConfigEntity();
            created.setId(1L);
            created.setCollectsConsideration(false);
            created.setTcsEnabled(true);
            created.setTcsRate(new BigDecimal("1.0000"));
            return platformRepository.save(created);
        });
    }

    private static PlatformGstConfigDTO toPlatformDto(PlatformGstConfigEntity entity) {
        PlatformGstConfigDTO dto = new PlatformGstConfigDTO();
        dto.setOperatorLegalName(entity.getOperatorLegalName());
        dto.setOperatorGstin(entity.getOperatorGstin());
        dto.setOperatorStateCode(entity.getOperatorStateCode());
        dto.setCollectsConsideration(entity.isCollectsConsideration());
        dto.setTcsEnabled(entity.isTcsEnabled());
        dto.setTcsRate(entity.getTcsRate());
        return dto;
    }

    private static BusinessGstConfigDTO toBusinessDto(BusinessEntity business) {
        BusinessGstConfigDTO dto = new BusinessGstConfigDTO();
        dto.setBusinessId(business.getId());
        dto.setBusinessName(business.getBusinessName());
        dto.setGstin(business.getGstin());
        dto.setTaxpayerType(business.getTaxpayerType());
        dto.setGstStateCode(business.getGstStateCode());
        dto.setEnrolmentNumber(business.getEnrolmentNumber());
        dto.setPan(business.getPan());
        return dto;
    }

    private static String firstState(String storeState, String businessState) {
        return storeState != null && !storeState.isBlank() ? storeState : businessState;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public record SellerContext(BusinessEntity business, StoreEntity store, String sellerState,
                                String placeOfSupply, String supplyType, PlatformGstConfigEntity platform) {}
    public record LineTax(String hsnSac, String classification) {}
    public record Settlement(SellerContext seller, BigDecimal taxableValue, GstRules.TcsSplit tcs,
                             BigDecimal sellerSettlement) {}
}
