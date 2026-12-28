package biz.craftline.server.feature.ordermanagement.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;

/**
 * Data Transfer Object for BookingDetails.
 * Encapsulates service booking details for an order item.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingDetailsDTO {
    private Long id;
    private Long storeId;
    private String storeName;
    private Long customerId;
    private Long serviceId;
    private List<Long> serviceIds;
    private List<Long> addOnIds;
    private Long orderItemId;
    private Long subscriptionId;
    private Long subscriptionSeatId;
    private Long invoiceId;
    private Boolean payAtBooking;
    /** Appointment date for the service */
    private Date appointmentDate;

    /** Preserve the scheduling calendar day even when midnight serializes to the previous UTC day. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    public String getAppointmentDay() {
        if (appointmentDate == null) return null;
        return java.time.Instant.ofEpochMilli(appointmentDate.getTime())
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
    }

    /** Appointment time for the service */
    private String appointmentTime;
    /** Location type: STORE, HOME, ONLINE */
    private String locationType;
    /** Address for home service */
    private String address;
    /** Optional remote meeting link or note */
    private String meetingLink;
    /** Staff ID assigned to the service */
    private Long staffId;
    private java.util.Map<Long, Long> serviceStaff;
    /** Booking status: PENDING, CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, NO_SHOW */
    private String bookingStatus;
    /** Notes */
    private String notes;
    /** Duration in minutes */
    private Integer durationMinutes;
    private String customerName;
    private String serviceName;
    private String staffName;
}

