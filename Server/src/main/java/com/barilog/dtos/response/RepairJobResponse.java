package com.barilog.dtos.response;

import com.barilog.entities.RepairJobStatus;

import java.time.Instant;

public record RepairJobResponse(
        Long id,
        Long buildingId,
        String buildingName,
        String title,
        String equipmentName,
        String description,
        Long workOrderId,
        Long incidentId,
        RepairJobStatus status,
        int quotationCount,
        String awardedVendorName,
        String createdByName,
        Instant createdAt,
        Instant updatedAt
) {}
