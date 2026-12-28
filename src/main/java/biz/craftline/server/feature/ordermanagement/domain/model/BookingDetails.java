
package biz.craftline.server.feature.ordermanagement.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.List;

/**
 * Domain model for BookingDetails.
 * Represents service booking details for an order item.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingDetails {

    private Long id;
    /** Store where service is booked */
    private Long storeId;
    /** Customer who booked */
    private Long customerId;
    /** Service ID being booked */
    private Long serviceId;
    private List<Long> serviceIds;
    private List<Long> addOnIds;
    /** Order item ID this booking belongs to */
    private Long orderItemId;
    private Long subscriptionId;
    private Long subscriptionSeatId;
    private Long invoiceId;
    /** Create-only: collect walk-in cash when the booking is saved. */
    private Boolean payAtBooking;
    /** Appointment date for the service */
    private Date appointmentDate;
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
    /** Additional notes */
    private String notes;
    /** Duration in minutes */
    private Integer durationMinutes;
    private String customerName;
    private String serviceName;
    private String staffName;
}