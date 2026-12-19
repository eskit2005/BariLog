package com.barilog.dtos.response;

import com.barilog.entities.RecurrencePattern;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PreventiveScheduleResponse(
        Long id,
        Long buildingId,
        String buildingName,
        String title,
        String equipmentName,
        String description,
        RecurrencePattern recurrencePattern,
        LocalDate startDate,
        LocalDate nextDueDate,
        Boolean isActive,
        Long assignedStaffId,
        String assignedStaffName,
        String checklistName,
        String checklistDescription,
        List<ChecklistItemResponse> checklistItems,
        String createdByName,
        String updatedByName,
        Instant createdAt,
        Instant updatedAt
) {
    public record ChecklistItemResponse(
            Long id,
            Integer sortOrder,
            String itemLabel,
            Boolean isRequired
    ) {}
}
