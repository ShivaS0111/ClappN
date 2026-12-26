package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SellSubscriptionRequest {
    private Long storeId;
    private Long packageId;
    private Integer termMonths;
    private Long buyerCustomerId;
    private Boolean acceptedTerms;
    private Long cashReceivedMinor;
    private List<Long> seatCustomerIds = new ArrayList<>();
    private Long previousSubscriptionId;
}
