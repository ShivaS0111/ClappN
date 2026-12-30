package biz.craftline.server.feature.customermanagement.api.dto;

import java.time.LocalDateTime;

public record CustomerCreditEntryDTO(
        Long id,
        Long storeId,
        Long orderId,
        String entryType,
        double amount,
        double balanceAfter,
        LocalDateTime createdAt
) {}
