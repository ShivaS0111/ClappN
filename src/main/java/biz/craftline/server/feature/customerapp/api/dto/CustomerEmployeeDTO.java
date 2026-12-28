package biz.craftline.server.feature.customerapp.api.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerEmployeeDTO {
    private Long id;
    private String name;
    /** Professional-specific price for the requested service. Null uses the service price. */
    private Double price;

    public CustomerEmployeeDTO(Long id, String name) {
        this(id, name, null);
    }
}
