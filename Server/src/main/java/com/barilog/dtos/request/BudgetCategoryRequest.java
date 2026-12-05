package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BudgetCategoryRequest(
        Long buildingId,
        @NotBlank(message = "Category name is required")
        @Size(max = 100, message = "Category name must be 100 characters or fewer")
        String name,
        @Size(max = 255, message = "Description must be 255 characters or fewer")
        String description
) {}
