package biz.craftline.server.feature.audit.api.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AuditEventDTO {
    private Long id;
    private LocalDateTime occurredAt;
    private Long actorUserId;
    private String actorEmail;
    private Long businessId;
    private Long storeId;
    private String action;
    private String resourceType;
    private String resourceId;
    private String httpMethod;
    private String path;
    private Integer statusCode;
    private String outcome;
    private String detail;
    private String requestId;
}
