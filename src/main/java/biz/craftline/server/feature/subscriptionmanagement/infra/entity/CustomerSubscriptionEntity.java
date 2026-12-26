package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "customer_subscription")
public class CustomerSubscriptionEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(name = "package_id", nullable = false)
    private Long packageId;

    @Column(name = "buyer_customer_id", nullable = false)
    private Long buyerCustomerId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "invoice_id")
    private Long invoiceId;

    @Column(name = "previous_subscription_id")
    private Long previousSubscriptionId;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "term_months", nullable = false)
    private Integer termMonths;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "terms_version", nullable = false)
    private Integer termsVersion;

    @Column(name = "accepted_terms", nullable = false, columnDefinition = "TEXT")
    private String acceptedTerms;

    @Column(name = "seat_count", nullable = false)
    private Integer seatCount;

    @CreationTimestamp
    @Column(name = "created_at")
    private Timestamp createdAt;

    @OneToMany(mappedBy = "subscription", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CustomerSubscriptionSeatEntity> seats = new ArrayList<>();

    @OneToMany(mappedBy = "subscription", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CustomerSubscriptionEntitlementEntity> entitlements = new ArrayList<>();
}
