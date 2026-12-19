package com.barilog.dtos.response;

import com.barilog.entities.ChecklistItemResultStatus;
import com.barilog.entities.WorkOrderStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PreventiveWorkOrderResponse(
        Long id,
        Long scheduleId,
        Long buildingId,
        String buildingName,
        String title,
        String equipmentName,
        String instructions,
        LocalDate scheduledDate,
        WorkOrderStatus status,
        boolean overdue,
        Long assignedStaffId,
        String assignedStaffName,
        String completedByName,
        Instant completedAt,
        String completionNotes,
        List<ChecklistResultResponse> checklistResults,
        Instant createdAt,
        Instant updatedAt
) {
    public record ChecklistResultResponse(
            Long id,
            Long checklistItemId,
            Integer sortOrder,
            String itemLabel,
            Boolean isRequired,
            ChecklistItemResultStatus resultStatus,
            String notes,
            Instant updatedAt
    ) {}
}
