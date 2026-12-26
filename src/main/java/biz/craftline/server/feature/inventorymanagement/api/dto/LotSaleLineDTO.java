package biz.craftline.server.feature.inventorymanagement.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotSaleLineDTO {
    private String currencyCode;
    private int quantity;
    private double unitPrice;
    private double discount;
    private double amount;
}
