package com.barilog.dtos.response;

import com.barilog.entities.QuotationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record QuotationResponse(
        Long id,
        Long buildingId,
        Long repairJobId,
        String repairJobTitle,
        Long vendorId,
        String vendorName,
        String vendorTradeSpecialty,
        BigDecimal vendorRating,
        BigDecimal quotedAmount,
        LocalDate quotationDate,
        LocalDate validUntil,
        QuotationStatus status,
        String evaluationNotes,
        Long documentAttachmentId,
        String documentFileName,
        LocalDate awardedDate,
        String awardNotes,
        String awardedByName,
        Instant createdAt,
        Instant updatedAt
) {}
