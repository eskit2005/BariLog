package com.barilog.dtos.response;

import com.barilog.entities.InvoicePaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record VendorInvoiceResponse(
        Long id,
        Long buildingId,
        Long vendorId,
        String vendorName,
        Long repairJobId,
        String repairJobTitle,
        Long quotationId,
        String invoiceNumber,
        LocalDate invoiceDate,
        BigDecimal amount,
        InvoicePaymentStatus paymentStatus,
        LocalDate paymentDate,
        String notes,
        Long invoiceAttachmentId,
        String invoiceFileName,
        Long receiptAttachmentId,
        String receiptFileName,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {}
