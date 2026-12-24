package biz.craftline.server.feature.ordermanagement.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PackageContent {
    private String itemType;
    private Long itemId;
    private String name;
    private Integer quantity;
}
