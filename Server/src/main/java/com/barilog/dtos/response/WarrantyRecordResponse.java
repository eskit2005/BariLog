package com.barilog.dtos.response;

import java.time.Instant;
import java.time.LocalDate;

public record WarrantyRecordResponse(
        Long id,
        Long buildingId,
        String equipmentName,
        Long preventiveScheduleId,
        String preventiveScheduleTitle,
        Long vendorId,
        String vendorName,
        String supplierName,
        String warrantyNumber,
        LocalDate startDate,
        LocalDate expiryDate,
        boolean expired,
        long daysUntilExpiry,
        String notes,
        Long documentAttachmentId,
        String documentFileName,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {}
