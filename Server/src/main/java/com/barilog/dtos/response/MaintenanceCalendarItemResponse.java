package com.barilog.dtos.response;

import com.barilog.entities.RecurrencePattern;

import java.time.LocalDate;

public record MaintenanceCalendarItemResponse(
        Long workOrderId,
        Long scheduleId,
        Long buildingId,
        String buildingName,
        String title,
        String equipmentName,
        LocalDate scheduledDate,
        String status,
        boolean generated,
        boolean overdue,
        String assignedStaffName,
        RecurrencePattern recurrencePattern
) {}
