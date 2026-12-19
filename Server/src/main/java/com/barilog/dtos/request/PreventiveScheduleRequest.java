package com.barilog.dtos.request;

import com.barilog.entities.RecurrencePattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record PreventiveScheduleRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotBlank(message = "title is required")
        @Size(max = 150, message = "title must be 150 characters or fewer")
        String title,
        @NotBlank(message = "equipmentName is required")
        @Size(max = 150, message = "equipmentName must be 150 characters or fewer")
        String equipmentName,
        String description,
        @NotNull(message = "recurrencePattern is required (WEEKLY, MONTHLY, QUARTERLY, ANNUALLY)")
        RecurrencePattern recurrencePattern,
        @NotNull(message = "startDate is required")
        LocalDate startDate,
        Long assignedStaffId,
        @Size(max = 150, message = "checklistName must be 150 characters or fewer")
        String checklistName,
        @Size(max = 255, message = "checklistDescription must be 255 characters or fewer")
        String checklistDescription,
        @Valid List<ChecklistItemInput> checklistItems
) {
    public record ChecklistItemInput(
            @NotBlank(message = "Checklist item label is required")
            @Size(max = 255, message = "Checklist item label must be 255 characters or fewer")
            String itemLabel,
            Boolean isRequired
    ) {}
}
