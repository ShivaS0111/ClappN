package biz.craftline.server.feature.subscriptionmanagement.infra.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

@Data
@Entity
@Table(name = "store_subscription_package")
public class StoreSubscriptionPackageEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    @Column(nullable = false)
    private String name;

    private String description;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "search_names", columnDefinition = "json")
    private java.util.List<String> searchNames;

    @Column(name = "seat_count", nullable = false)
    private Integer seatCount;

    @Column(name = "terms_text", nullable = false, columnDefinition = "TEXT")
    private String termsText;

    @Column(name = "terms_version", nullable = false)
    private Integer termsVersion;

    @Column(nullable = false)
    private Boolean active;

    @CreationTimestamp
    @Column(name = "created_at")
    private Timestamp createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Timestamp updatedAt;

    @OneToMany(mappedBy = "pkg", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StoreSubscriptionPackageServiceEntity> services = new ArrayList<>();

    @OneToMany(mappedBy = "pkg", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StoreSubscriptionPackageTermEntity> terms = new ArrayList<>();
}
