package com.barilog.dtos.request;

import com.barilog.entities.FinancialEntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FinancialRecordRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotNull(message = "entryType is required (INCOME or EXPENSE)") FinancialEntryType entryType,
        @NotBlank(message = "category is required") String category,
        @NotBlank(message = "title is required") String title,
        String vendorOrSource,
        @NotNull(message = "amount is required") @DecimalMin(value = "0.00", message = "amount must be zero or more") BigDecimal amount,
        @NotNull(message = "entryDate is required") LocalDate entryDate,
        String notes
) {}
