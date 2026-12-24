package biz.craftline.server.feature.audit.infra.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "audit_event")
public class AuditEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "actor_email", length = 255)
    private String actorEmail;

    @Column(name = "business_id")
    private Long businessId;

    @Column(name = "store_id")
    private Long storeId;

    @Column(nullable = false, length = 64)
    private String action;

    @Column(name = "resource_type", length = 64)
    private String resourceType;

    @Column(name = "resource_id", length = 64)
    private String resourceId;

    @Column(name = "http_method", length = 16)
    private String httpMethod;

    @Column(length = 255)
    private String path;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(nullable = false, length = 16)
    private String outcome;

    @Column(length = 1024)
    private String detail;

    @Column(name = "request_id", length = 64)
    private String requestId;
}
