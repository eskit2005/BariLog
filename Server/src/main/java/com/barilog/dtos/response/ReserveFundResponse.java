package com.barilog.dtos.response;

import java.math.BigDecimal;
import java.time.Instant;

public record ReserveFundResponse(
        Long buildingId,
        BigDecimal sinkingFundBalance,
        BigDecimal reserveFundBalance,
        BigDecimal totalReserves,
        BigDecimal monthlySinkingContribution,
        String notes,
        String updatedByName,
        Instant updatedAt
) {}
