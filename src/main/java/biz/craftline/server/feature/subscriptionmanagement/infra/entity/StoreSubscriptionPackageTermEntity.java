package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "store_subscription_package_term")
public class StoreSubscriptionPackageTermEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "package_id", nullable = false)
    private StoreSubscriptionPackageEntity pkg;

    @Column(name = "term_months", nullable = false)
    private Integer termMonths;

    @Column(nullable = false)
    private Double price;
}
