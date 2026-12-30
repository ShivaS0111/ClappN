package biz.craftline.server.feature.customermanagement.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreditRepaymentRequest(@NotNull @Positive Long amountMinor) {}
