package biz.craftline.server.feature.gstcompliance.infra.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "platform_gst_config")
public class PlatformGstConfigEntity {
    @Id
    private Long id;

    @Column(name = "operator_legal_name")
    private String operatorLegalName;

    @Column(name = "operator_gstin")
    private String operatorGstin;

    @Column(name = "operator_state_code")
    private String operatorStateCode;

    @Column(name = "collects_consideration", nullable = false)
    private boolean collectsConsideration;

    @Column(name = "tcs_enabled", nullable = false)
    private boolean tcsEnabled = true;

    @Column(name = "tcs_rate", nullable = false, precision = 6, scale = 4)
    private BigDecimal tcsRate = new BigDecimal("1.0000");

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
