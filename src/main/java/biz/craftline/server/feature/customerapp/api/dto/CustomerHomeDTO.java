package biz.craftline.server.feature.customerapp.api.dto;

import biz.craftline.server.feature.ordermanagement.api.dto.BookingDetailsDTO;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
public class CustomerHomeDTO {
    private String customerName;
    private List<CustomerSubscriptionViewDTO> subscriptions = new ArrayList<>();
    public record VisitFeedback(Integer rating, String comment) {}
    private java.util.Map<Long, VisitFeedback> visitFeedback = new java.util.HashMap<>();
    private List<BookingDetailsDTO> bookings = new ArrayList<>();

    @Data
    public static class CustomerSubscriptionViewDTO {
        private Long id;
        private Long storeId;
        private String storeName;
        private String packageName;
        private Long previousSubscriptionId;
        private LocalDate purchasedOn;
        private List<VisitEntry> history = new ArrayList<>();
        private String status;
        private LocalDate startDate;
        private LocalDate endDate;
        private String acceptedTerms;
        private Integer seatCount;
        private Long seatId;
        private Long customerId;
        private Boolean customerMayChooseEmployee;
        private Integer customerCancelHours;
        private List<SeatViewDTO> seats = new ArrayList<>();
        private List<VisitViewDTO> visits = new ArrayList<>();
    }

    @Data
    public static class SeatViewDTO {
        private Long id;
        private Long customerId;
        private String customerName;
        private Integer seatNumber;
    }

    public record VisitEntry(Long bookingId, Long storeServiceId, String status) {}

    @Data
    public static class VisitViewDTO {
        private Long storeServiceId;
        private String serviceName;
        private Integer durationMinutes;
        private String visitLocation;
        private Boolean unlimited;
        private Integer remainingVisits;
        private Integer reservedVisits;
        private Integer visitQuota;
        private Integer usedVisits;
        private Integer availableVisits;
    }
}
