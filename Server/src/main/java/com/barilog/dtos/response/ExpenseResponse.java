package com.barilog.dtos.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ExpenseResponse(
        Long id,
        Long buildingId,
        Long categoryId,
        String categoryName,
        Boolean categoryActive,
        LocalDate expenseDate,
        String description,
        BigDecimal amount,
        String vendorName,
        String vendorContact,
        String voucherNumber,
        LocalDate voucherDate,
        String notes,
        String createdByName,
        String updatedByName,
        Instant createdAt,
        Instant updatedAt
) {}
