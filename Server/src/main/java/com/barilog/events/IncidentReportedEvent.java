package com.barilog.events;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;

/**
 * Published when an incident is reported (Feature 17).
 * Feature 18 (Smart Notifications) can listen to this event to notify the
 * responsible people. Feature 17 itself sends no alerts.
 */
@Getter
@AllArgsConstructor
public class IncidentReportedEvent {
    private final Long incidentId;
    private final Long buildingId;
    private final String buildingName;
    private final Long apartmentId;
    private final String unitNumber;
    private final Long reporterId;
    private final String reporterName;
    private final String reporterRole;
    private final String type;
    private final String note;
    private final Instant occurredAt;
}
