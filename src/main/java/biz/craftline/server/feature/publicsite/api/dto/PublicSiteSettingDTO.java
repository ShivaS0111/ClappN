package biz.craftline.server.feature.publicsite.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublicSiteSettingDTO {
    private String theme;
    private String contentMode;
    private boolean visitorThemeSwitch;
    private boolean visitorContentSwitch;
    private List<String> themes;
    private List<String> contentModes;
}
