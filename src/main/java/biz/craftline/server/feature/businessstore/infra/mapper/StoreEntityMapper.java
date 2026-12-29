package biz.craftline.server.feature.businessstore.infra.mapper;

import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.entity.StoreEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class StoreEntityMapper {

    @Autowired BusinessEntityMapper mapper;

    public Store toDomain(StoreEntity entity) {
        Business business=null;
        if(entity.getBusiness()!=null){
            business = mapper.toDomain(entity.getBusiness());
        }
        return Store.builder()
                .id(entity.getId())
                .storeName(entity.getStoreName())
                .countryCode(entity.getCountryCode())
                .description(entity.getDescription())
                .status(entity.getStatus())
                .businessType(entity.getBusinessType())
                .business(business)
                .addressId(entity.getAddressId())
                .address(entity.getAddress())
                .area(entity.getArea())
                .city(entity.getCity())
                .state(entity.getState())
                .latitude(entity.getLatitude())
                .longitude(entity.getLongitude())
                .offerProducts(entity.getOfferProducts())
                .offerServices(entity.getOfferServices())
                .offerPackages(entity.getOfferPackages())
                .phone(entity.getPhone())
                .email(entity.getEmail())
                .manager(entity.getManager())
                .hours(entity.getHours())
                .bannerUrl(entity.getBannerUrl())
                .galleryUrls(entity.getGalleryUrls())
                .acceptLowerClientDiscount(entity.getAcceptLowerClientDiscount())
                .customerMayChooseEmployee(entity.getCustomerMayChooseEmployee())
                .customerCancelHours(entity.getCustomerCancelHours())
                .createdAt(entity.getCreatedAt() != null ? entity.getCreatedAt().toLocalDateTime() : null)
                .updatedAt(entity.getUpdatedAt() != null ? entity.getUpdatedAt().toLocalDateTime() : null)
                .build();
    }

    public StoreEntity toEntity(Store store, BusinessEntity owningBusiness) {
        return StoreEntity.builder()
                .id(store.getId())
                .storeName(store.getStoreName())
                .countryCode(store.getCountryCode())
                .description(store.getDescription())
                .status(store.getStatus())
                .businessType(store.getBusinessType())
                .business(owningBusiness)
                .addressId(store.getAddressId())
                .address(store.getAddress())
                .area(store.getArea())
                .city(store.getCity())
                .state(store.getState())
                .latitude(store.getLatitude())
                .longitude(store.getLongitude())
                .offerProducts(store.getOfferProducts())
                .offerServices(store.getOfferServices())
                .offerPackages(store.getOfferPackages())
                .phone(store.getPhone())
                .email(store.getEmail())
                .manager(store.getManager())
                .hours(store.getHours())
                .bannerUrl(store.getBannerUrl())
                .galleryUrls(store.getGalleryUrls())
                .acceptLowerClientDiscount(store.getAcceptLowerClientDiscount())
                .customerMayChooseEmployee(store.getCustomerMayChooseEmployee() != null ? store.getCustomerMayChooseEmployee() : false)
                .customerCancelHours(store.getCustomerCancelHours() != null ? store.getCustomerCancelHours() : 2)
                .build();
    }
}
