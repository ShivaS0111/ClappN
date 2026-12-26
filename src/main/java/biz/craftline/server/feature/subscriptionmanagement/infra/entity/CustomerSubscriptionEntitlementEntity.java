package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "customer_subscription_entitlement")
public class CustomerSubscriptionEntitlementEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private CustomerSubscriptionEntity subscription;

    @Column(name = "store_service_id", nullable = false)
    private Long storeServiceId;

    @Column(nullable = false)
    private Boolean unlimited;

    @Column(name = "visit_quota")
    private Integer visitQuota;

    @Column(name = "remaining_visits")
    private Integer remainingVisits;
}
