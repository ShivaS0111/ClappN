package biz.craftline.server.feature.customerapp.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSlotDTO {
    private String time;
    private boolean available;
}
