package com.barilog.dtos.request;

import com.barilog.entities.InvoicePaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record VendorInvoiceRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotNull(message = "vendorId is required") Long vendorId,
        Long repairJobId,
        Long quotationId,
        @NotBlank(message = "invoiceNumber is required")
        @Size(max = 100, message = "invoiceNumber must be 100 characters or fewer")
        String invoiceNumber,
        @NotNull(message = "invoiceDate is required") LocalDate invoiceDate,
        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be greater than zero")
        BigDecimal amount,
        InvoicePaymentStatus paymentStatus,
        LocalDate paymentDate,
        String notes
) {}
