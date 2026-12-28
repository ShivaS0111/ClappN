package biz.craftline.server.feature.ordermanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "booking_service")
public class BookingServiceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "store_service_id", nullable = false)
    private Long storeServiceId;

    @Column(name = "staff_id")
    private Long staffId;

    /** Professional-specific price agreed when the booking was made. Null uses the store service price. */
    @Column(name = "staff_price", precision = 12, scale = 2)
    private java.math.BigDecimal staffPrice;
}
