package biz.craftline.server.feature.gstcompliance.api.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PlatformGstConfigDTO {
    private String operatorLegalName;
    private String operatorGstin;
    private String operatorStateCode;
    private boolean collectsConsideration;
    private boolean tcsEnabled;
    private BigDecimal tcsRate;
}
