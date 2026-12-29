package biz.craftline.server.feature.businesstype.api.request;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AddNewBusinessProductRequest {

    @NotNull(message = "Product name should not be null")
    private String name;

    private String desc;

    private List<String> searchNames;

    private int status;

    /** Tenant that owns this catalog item. Required for non–SYSTEM_ADMIN creators. */
    private Long businessId;

    private Long businessTypeId;
    private List<Long> businessTypeIds;
    private Long brandId;
    private List<Long> brandIds;

    //@NotNull(message = "categories should not be null")
    private List<Long> categories;

    /** Optional business default price; omit if unset. */
    private Float amount;

    /** Optional maximum retail price; omit if unset. */
    private Float mrp;

    private GstDefaults gstDefaults;
    private String hsnCode;
    private String taxClassification;

    private Long currency;

    private String thumbnailUrl;

    private String galleryUrls;

}