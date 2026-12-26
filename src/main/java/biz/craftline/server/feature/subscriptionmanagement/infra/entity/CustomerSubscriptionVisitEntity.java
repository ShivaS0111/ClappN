package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Data
@Entity
@Table(name = "customer_subscription_visit")
public class CustomerSubscriptionVisitEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subscription_id", nullable = false)
    private Long subscriptionId;

    @Column(name = "seat_id", nullable = false)
    private Long seatId;

    @Column(name = "booking_id", nullable = false)
    private Long bookingId;

    @Column(name = "store_service_id", nullable = false)
    private Long storeServiceId;

    @Column(nullable = false, length = 32)
    private String status;

    @CreationTimestamp
    @Column(name = "created_at")
    private Timestamp createdAt;
}
