package com.barilog.dtos.response;

import com.barilog.entities.NotificationCategory;
import com.barilog.entities.NotificationPriority;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        Long buildingId,
        String buildingName,
        NotificationCategory category,
        String title,
        String message,
        String actionUrl,
        NotificationPriority priority,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
}
