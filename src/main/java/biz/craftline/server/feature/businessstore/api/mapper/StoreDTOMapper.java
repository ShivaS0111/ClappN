package biz.craftline.server.feature.businessstore.api.mapper;

import biz.craftline.server.feature.businessstore.domain.model.StoreCurrency;
import biz.craftline.server.feature.businessstore.api.dto.BusinessDTO;
import biz.craftline.server.feature.businessstore.api.dto.StoreDTO;
import biz.craftline.server.feature.businessstore.api.request.AddNewStoreRequest;
import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.domain.model.Store;
import org.springframework.stereotype.Component;

/**
 * Mapper for converting between StoreDTO, AddNewStoreRequest, and Store domain model.
 */
@Component
public class StoreDTOMapper {
    private final BusinessDTOMapper mapper;

    public StoreDTOMapper(BusinessDTOMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Converts an AddNewStoreRequest to a Store domain model.
     *
     * @param request the AddNewStoreRequest
     * @return the Store domain model
     */
    public Store toDomain(AddNewStoreRequest request) {
        return Store.builder()
                .storeName(request.getStoreName())
                .countryCode(request.getCountryCode())
                .description(request.getDescription())
                .status(request.getStatus())
                .business(Business.builder().id(request.getBusinessId()).build())
                .businessType(request.getBusinessType())
                .address(request.getAddress())
                .area(request.getArea())
                .city(request.getCity())
                .state(request.getState())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .offerProducts(request.getOfferProducts())
                .offerServices(request.getOfferServices())
                .offerPackages(request.getOfferPackages())
                .capabilities(request.getCapabilities())
                .addressId(request.getAddressId())
                .phone(request.getPhone())
                .email(request.getEmail())
                .hours(request.getHours())
                .bannerUrl(request.getBannerUrl())
                .galleryUrls(request.getGalleryUrls())
                .build();
    }

    /**
     * Converts a StoreDTO to a Store domain model.
     *
     * @param dto the StoreDTO
     * @return the Store domain model
     */
    public Store toDomain(StoreDTO dto) {
        Business business = null;
        if (dto.getBusiness() != null) {
            business = mapper.toDomain(dto.getBusiness());
        }
        return Store.builder()
                .id(dto.getId())
                .storeName(dto.getStoreName())
                .countryCode(dto.getCountryCode())
                .description(dto.getDescription())
                .status(dto.getStatus())
                .business(business)
                .businessType(dto.getBusinessType())
                .business( dto.getBusiness() != null ? mapper.toDomain(dto.getBusiness()) : null)
                .addressId(dto.getAddressId())
                .address(dto.getAddress())
                .area(dto.getArea())
                .city(dto.getCity())
                .state(dto.getState())
                .latitude(dto.getLatitude())
                .longitude(dto.getLongitude())
                .offerProducts(dto.getOfferProducts())
                .offerServices(dto.getOfferServices())
                .offerPackages(dto.getOfferPackages())
                .phone(dto.getPhone())
                .email(dto.getEmail())
                .manager(dto.getManager())
                .hours(dto.getHours())
                .bannerUrl(dto.getBannerUrl())
                .galleryUrls(dto.getGalleryUrls())
                .acceptLowerClientDiscount(dto.getAcceptLowerClientDiscount())
                .customerMayChooseEmployee(dto.getCustomerMayChooseEmployee())
                .customerCancelHours(dto.getCustomerCancelHours())
                .createdAt(dto.getCreatedAt())
                .updatedAt(dto.getUpdatedAt())
                .build();
    }

    /**
     * Converts a Store domain model to a StoreDTO.
     *
     * @param store the Store domain model
     * @return the StoreDTO
     */
    public StoreDTO toDTO(Store store) {
        BusinessDTO businessDTO = null;
        if (store.getBusiness() != null) {
            businessDTO = mapper.toDTO(store.getBusiness());
        }
        return StoreDTO.builder()
                .id(store.getId())
                .storeName(store.getStoreName())
                .countryCode(store.getCountryCode())
                .currencyCode(StoreCurrency.code(store.getCountryCode()))
                .description(store.getDescription())
                .status(store.getStatus())
                .business(businessDTO)
                .businessType(store.getBusinessType())
                .business( store.getBusiness() != null ? mapper.toDTO(store.getBusiness()) : null)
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
                .capabilityOverrides(store.getCapabilityOverrides())
                .phone(store.getPhone())
                .email(store.getEmail())
                .manager(store.getManager())
                .hours(store.getHours())
                .bannerUrl(store.getBannerUrl())
                .galleryUrls(store.getGalleryUrls())
                .acceptLowerClientDiscount(store.getAcceptLowerClientDiscount())
                .customerMayChooseEmployee(store.getCustomerMayChooseEmployee())
                .customerCancelHours(store.getCustomerCancelHours())
                .createdAt(store.getCreatedAt())
                .updatedAt(store.getUpdatedAt())
                .build();
    }
}
