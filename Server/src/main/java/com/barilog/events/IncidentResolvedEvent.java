package com.barilog.events;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

/**
 * Published when a manager marks an incident resolved (Feature 17).
 * Feature 18 (Smart Notifications) can listen to this event to notify the
 * reporter. Feature 17 itself sends no alerts.
 */
@Getter
@AllArgsConstructor
public class IncidentResolvedEvent {
    private final Long incidentId;
    private final Long buildingId;
    private final String buildingName;
    private final Long resolvedById;
    private final String resolvedByName;
    private final Instant occurredAt;
}
