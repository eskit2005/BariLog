package com.barilog.dtos.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record ReserveFundUpdateRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotNull(message = "sinkingFundBalance is required") @DecimalMin(value = "0.00", message = "sinkingFundBalance must be zero or more") BigDecimal sinkingFundBalance,
        @NotNull(message = "reserveFundBalance is required") @DecimalMin(value = "0.00", message = "reserveFundBalance must be zero or more") BigDecimal reserveFundBalance,
        @NotNull(message = "monthlySinkingContribution is required") @DecimalMin(value = "0.00", message = "monthlySinkingContribution must be zero or more") BigDecimal monthlySinkingContribution,
        String notes
) {}
