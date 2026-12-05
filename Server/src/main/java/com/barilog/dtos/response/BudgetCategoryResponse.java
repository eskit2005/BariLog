package com.barilog.dtos.response;

import java.time.Instant;

public record BudgetCategoryResponse(
        Long id,
        Long buildingId,
        String name,
        String description,
        Boolean isDefault,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {}
