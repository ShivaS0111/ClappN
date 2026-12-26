package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "customer_subscription_seat")
public class CustomerSubscriptionSeatEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private CustomerSubscriptionEntity subscription;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "seat_number", nullable = false)
    private Integer seatNumber;

    @Column(name = "buyer_seat", nullable = false)
    private Boolean buyerSeat;

    @Column(name = "user_id")
    private Long userId;
}
