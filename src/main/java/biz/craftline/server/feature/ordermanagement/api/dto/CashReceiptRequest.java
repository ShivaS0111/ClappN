package biz.craftline.server.feature.ordermanagement.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CashReceiptRequest(@NotNull @PositiveOrZero Long amountReceivedMinor) {}
