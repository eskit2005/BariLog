package com.barilog.dtos.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotNull(message = "categoryId is required") Long categoryId,
        @NotNull(message = "expenseDate is required") LocalDate expenseDate,
        @NotBlank(message = "description is required")
        @Size(max = 255, message = "description must be 255 characters or fewer")
        String description,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than zero")
        BigDecimal amount,
        @Size(max = 150, message = "vendorName must be 150 characters or fewer")
        String vendorName,
        @Size(max = 150, message = "vendorContact must be 150 characters or fewer")
        String vendorContact,
        @Size(max = 100, message = "voucherNumber must be 100 characters or fewer")
        String voucherNumber,
        LocalDate voucherDate,
        String notes
) {}
