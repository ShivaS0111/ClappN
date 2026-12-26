package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

@Data
public class SubscriptionPackageTermDTO {
    private Integer termMonths;
    private Double price;
}
