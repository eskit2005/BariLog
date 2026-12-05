package com.barilog.dtos.request;

import com.barilog.entities.BudgetPeriodType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record BudgetAllocationRequest(
        Long buildingId,
        Long categoryId,
        BudgetPeriodType periodType,
        @Min(value = 2000, message = "budgetYear must be between 2000 and 2100")
        @Max(value = 2100, message = "budgetYear must be between 2000 and 2100")
        Integer budgetYear,
        @Min(value = 1, message = "budgetMonth must be between 1 and 12")
        @Max(value = 12, message = "budgetMonth must be between 1 and 12")
        Integer budgetMonth,
        @NotNull(message = "allocatedAmount is required")
        @DecimalMin(value = "0.00", message = "allocatedAmount must be zero or greater")
        BigDecimal allocatedAmount,
        String notes
) {}
