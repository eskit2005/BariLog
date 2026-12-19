package com.barilog.dtos.request;

import com.barilog.entities.QuotationStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record QuotationRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotNull(message = "repairJobId is required") Long repairJobId,
        @NotNull(message = "vendorId is required") Long vendorId,
        @NotNull(message = "quotedAmount is required")
        @DecimalMin(value = "0.01", message = "quotedAmount must be greater than zero")
        BigDecimal quotedAmount,
        @NotNull(message = "quotationDate is required") LocalDate quotationDate,
        LocalDate validUntil,
        QuotationStatus status,
        String evaluationNotes
) {}
