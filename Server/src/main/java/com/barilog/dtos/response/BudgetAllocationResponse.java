package com.barilog.dtos.response;

import com.barilog.entities.BudgetPeriodType;

import java.math.BigDecimal;
import java.time.Instant;

public record BudgetAllocationResponse(
        Long id,
        Long buildingId,
        Long categoryId,
        String categoryName,
        Boolean categoryActive,
        BudgetPeriodType periodType,
        Integer budgetYear,
        Integer budgetMonth,
        BigDecimal allocatedAmount,
        String notes,
        String createdByName,
        String updatedByName,
        Instant createdAt,
        Instant updatedAt
) {}
