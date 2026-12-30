package biz.craftline.server.feature.publicsite.application.service;

import biz.craftline.server.feature.publicsite.api.dto.PublicSiteSettingDTO;
import biz.craftline.server.feature.publicsite.infra.entity.PublicSiteSettingEntity;
import biz.craftline.server.feature.publicsite.infra.repository.PublicSiteSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PublicSiteSettingService {

    public static final long SETTING_ID = 1L;
    public static final List<String> THEMES = List.of("harbor", "linen", "ink", "grove");
    public static final List<String> CONTENT_MODES = List.of("regular", "detailed");
    private static final Set<String> THEME_SET = Set.copyOf(THEMES);
    private static final Set<String> MODE_SET = Set.copyOf(CONTENT_MODES);

    private final PublicSiteSettingRepository repository;

    @Transactional
    public PublicSiteSettingDTO current() {
        return toDto(loadOrCreate());
    }

    @Transactional
    public PublicSiteSettingDTO save(PublicSiteSettingDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("Public site settings are required");
        }
        String theme = normalize(request.getTheme());
        String contentMode = normalize(request.getContentMode());
        if (!THEME_SET.contains(theme)) {
            throw new IllegalArgumentException("Theme must be harbor, linen, ink or grove");
        }
        if (!MODE_SET.contains(contentMode)) {
            throw new IllegalArgumentException("Content mode must be regular or detailed");
        }
        PublicSiteSettingEntity entity = loadOrCreate();
        entity.setTheme(theme);
        entity.setContentMode(contentMode);
        entity.setVisitorThemeSwitch(request.isVisitorThemeSwitch());
        entity.setVisitorContentSwitch(request.isVisitorContentSwitch());
        entity.setUpdatedAt(LocalDateTime.now());
        return toDto(repository.save(entity));
    }

    private PublicSiteSettingEntity loadOrCreate() {
        return repository.findById(SETTING_ID).orElseGet(() -> {
            PublicSiteSettingEntity created = new PublicSiteSettingEntity();
            created.setId(SETTING_ID);
            created.setTheme("harbor");
            created.setContentMode("detailed");
            created.setVisitorThemeSwitch(true);
            created.setVisitorContentSwitch(true);
            created.setUpdatedAt(LocalDateTime.now());
            return repository.save(created);
        });
    }

    private PublicSiteSettingDTO toDto(PublicSiteSettingEntity entity) {
        return PublicSiteSettingDTO.builder()
                .theme(entity.getTheme())
                .contentMode(entity.getContentMode())
                .visitorThemeSwitch(entity.isVisitorThemeSwitch())
                .visitorContentSwitch(entity.isVisitorContentSwitch())
                .themes(THEMES)
                .contentModes(CONTENT_MODES)
                .build();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
