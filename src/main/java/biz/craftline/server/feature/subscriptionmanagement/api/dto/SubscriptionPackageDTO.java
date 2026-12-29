package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SubscriptionPackageDTO {
    private Long id;
    private Long storeId;
    private String name;
    private String description;
    private List<String> searchNames;
    private Integer seatCount;
    private String termsText;
    private Integer termsVersion;
    private Boolean active;
    private List<SubscriptionPackageServiceDTO> services = new ArrayList<>();
    private List<SubscriptionPackageTermDTO> terms = new ArrayList<>();
}
