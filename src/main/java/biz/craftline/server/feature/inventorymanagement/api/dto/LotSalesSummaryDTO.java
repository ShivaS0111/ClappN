package biz.craftline.server.feature.inventorymanagement.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotSalesSummaryDTO {
    private Double total; // Only defined when there is at most one currency.
    private Map<String, Double> totalsByCurrency;
    @Builder.Default
    private List<LotSaleLineDTO> lines = new ArrayList<>();
}
