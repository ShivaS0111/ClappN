package biz.craftline.server.feature.customermanagement.api.dto;

import java.util.List;

public record CustomerCreditDTO(Long customerId, double creditBalance, List<CustomerCreditEntryDTO> entries) {}
