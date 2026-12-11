package biz.craftline.server.feature.businessstore.api.mapper;

import biz.craftline.server.feature.businessstore.domain.model.StoreItemPrice;
import biz.craftline.server.feature.businessstore.domain.model.StoreOfferedService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StoreOfferedServiceDTOMapperTest {
    private final StoreOfferedServiceDTOMapper mapper =
            new StoreOfferedServiceDTOMapper(new StoreItemPriceDTOMapper());

    @Test
    void mapsPriceWhenAvailableAndPreservesMissingPrice() {
        StoreOfferedService service = new StoreOfferedService();
        assertNull(mapper.toDTO(service).getPrice());

        service.setPrice(StoreItemPrice.builder().price(0.0).currency(7L).build());
        var price = mapper.toDTO(service).getPrice();
        assertEquals(0.0, price.getPrice());
        assertEquals(7L, price.getCurrency());
    }
}
