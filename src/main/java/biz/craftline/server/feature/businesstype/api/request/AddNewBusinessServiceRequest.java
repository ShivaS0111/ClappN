package biz.craftline.server.feature.businesstype.api.request;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;
import biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage;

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
public class AddNewBusinessServiceRequest {

    @NotNull(message = "Service name should not be null")
    private String name;

    private String desc;

    private List<String> searchNames;

    private Integer status;

    /** Tenant that owns this catalog item. Required for non–SYSTEM_ADMIN creators. */
    private Long businessId;

    private Long businessTypeId;

    private List<Long> businessTypeIds;
    private List<Long> brandIds;

    private List<Long> categoryIds;

    /** Optional business default price; omit if unset. */
    private Float amount;

    /** Optional maximum retail price; omit if unset. */
    private Float mrp;

    /** Minimum service cost; omit if unset. */
    private Float minCost;
    private String visitLocation;
    private ServiceCoverage coverage;

    private GstDefaults gstDefaults;
    private String sacCode;
    private String taxClassification;

    private Long currency;
    private Long duration;//in minutes

    private String thumbnailUrl;

    private String galleryUrls;

}