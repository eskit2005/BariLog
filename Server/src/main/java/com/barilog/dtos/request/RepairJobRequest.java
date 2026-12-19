package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RepairJobRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotBlank(message = "Repair job title is required")
        @Size(max = 180, message = "Title must be 180 characters or fewer")
        String title,
        @Size(max = 150, message = "Equipment name must be 150 characters or fewer")
        String equipmentName,
        String description,
        Long workOrderId,
        Long incidentId
) {}
