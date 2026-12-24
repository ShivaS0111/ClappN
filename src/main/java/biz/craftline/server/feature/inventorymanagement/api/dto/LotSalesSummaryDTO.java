package biz.craftline.server.feature.inventorymanagement.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotSalesSummaryDTO {
    private double total;
    @Builder.Default
    private List<LotSaleLineDTO> lines = new ArrayList<>();
}
