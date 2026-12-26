package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;

@Data
@Entity
@Table(name = "store_subscription_package_service")
public class StoreSubscriptionPackageServiceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "package_id", nullable = false)
    private StoreSubscriptionPackageEntity pkg;

    @Column(name = "store_service_id", nullable = false)
    private Long storeServiceId;

    @Column(nullable = false)
    private Boolean unlimited;

    @Column(name = "visit_quota")
    private Integer visitQuota;
}
