package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
public class CustomerSubscriptionDTO {
    private Long id;
    private Long storeId;
    private Long packageId;
    private String packageName;
    private Long buyerCustomerId;
    private Long orderId;
    private Long invoiceId;
    private Long previousSubscriptionId;
    private String status;
    private Integer termMonths;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer termsVersion;
    private String acceptedTerms;
    private Integer seatCount;
    private List<SeatDTO> seats = new ArrayList<>();
    private List<EntitlementDTO> entitlements = new ArrayList<>();

    @Data
    public static class SeatDTO {
        private Long id;
        private Long customerId;
        private Integer seatNumber;
        private Boolean buyerSeat;
        private Long userId;
        private String loginEmail;
    }

    @Data
    public static class EntitlementDTO {
        private Long storeServiceId;
        private Boolean unlimited;
        private Integer visitQuota;
        private Integer remainingVisits;
        private Integer reservedVisits;
    }
}
