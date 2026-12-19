package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record WarrantyRecordRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotBlank(message = "equipmentName is required")
        @Size(max = 150, message = "equipmentName must be 150 characters or fewer")
        String equipmentName,
        Long preventiveScheduleId,
        Long vendorId,
        @Size(max = 150, message = "supplierName must be 150 characters or fewer")
        String supplierName,
        @NotBlank(message = "warrantyNumber is required")
        @Size(max = 100, message = "warrantyNumber must be 100 characters or fewer")
        String warrantyNumber,
        @NotNull(message = "startDate is required") LocalDate startDate,
        @NotNull(message = "expiryDate is required") LocalDate expiryDate,
        String notes
) {}
