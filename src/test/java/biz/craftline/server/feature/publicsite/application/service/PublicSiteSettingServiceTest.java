package biz.craftline.server.feature.publicsite.application.service;

import biz.craftline.server.feature.publicsite.api.dto.PublicSiteSettingDTO;
import biz.craftline.server.feature.publicsite.infra.entity.PublicSiteSettingEntity;
import biz.craftline.server.feature.publicsite.infra.repository.PublicSiteSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicSiteSettingServiceTest {

    @Mock private PublicSiteSettingRepository repository;
    @InjectMocks private PublicSiteSettingService service;

    @Test
    void currentCreatesDefaultsWhenMissing() {
        when(repository.findById(1L)).thenReturn(Optional.empty());
        when(repository.save(any(PublicSiteSettingEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PublicSiteSettingDTO dto = service.current();

        assertEquals("harbor", dto.getTheme());
        assertEquals("detailed", dto.getContentMode());
        assertEquals(PublicSiteSettingService.THEMES, dto.getThemes());
    }

    @Test
    void saveRejectsUnknownTheme() {
        PublicSiteSettingDTO request = PublicSiteSettingDTO.builder()
                .theme("neon")
                .contentMode("regular")
                .visitorThemeSwitch(true)
                .visitorContentSwitch(false)
                .build();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> service.save(request));
        assertEquals("Theme must be harbor, linen, ink or grove", error.getMessage());
    }

    @Test
    void saveStoresAdminChoice() {
        PublicSiteSettingEntity existing = new PublicSiteSettingEntity();
        existing.setId(1L);
        existing.setTheme("harbor");
        existing.setContentMode("detailed");
        existing.setVisitorThemeSwitch(true);
        existing.setVisitorContentSwitch(true);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(PublicSiteSettingEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PublicSiteSettingDTO saved = service.save(PublicSiteSettingDTO.builder()
                .theme("Linen")
                .contentMode("Regular")
                .visitorThemeSwitch(false)
                .visitorContentSwitch(true)
                .build());

        ArgumentCaptor<PublicSiteSettingEntity> captor = ArgumentCaptor.forClass(PublicSiteSettingEntity.class);
        verify(repository).save(captor.capture());
        assertEquals("linen", captor.getValue().getTheme());
        assertEquals("regular", saved.getContentMode());
        assertEquals(false, saved.isVisitorThemeSwitch());
        assertEquals(true, saved.isVisitorContentSwitch());
    }
}
