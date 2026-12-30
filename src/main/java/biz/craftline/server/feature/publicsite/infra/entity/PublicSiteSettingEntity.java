package biz.craftline.server.feature.publicsite.infra.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "public_site_setting")
public class PublicSiteSettingEntity {
    @Id
    private Long id;

    @Column(nullable = false, length = 32)
    private String theme;

    @Column(name = "content_mode", nullable = false, length = 32)
    private String contentMode;

    @Column(name = "visitor_theme_switch", nullable = false)
    private boolean visitorThemeSwitch = true;

    @Column(name = "visitor_content_switch", nullable = false)
    private boolean visitorContentSwitch = true;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
