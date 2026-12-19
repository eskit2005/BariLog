package com.barilog.dtos.response;

import com.barilog.entities.IncidentStatus;
import com.barilog.entities.IncidentType;
import lombok.Data;

import java.time.Instant;

@Data
public class IncidentResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private Long apartmentId;
    private String unitNumber;
    private Long reporterId;
    private String reporterName;
    private String reporterRole;
    private IncidentType type;
    private String note;
    private IncidentStatus status;
    private Long resolvedById;
    private String resolvedByName;
    private Instant resolvedAt;
    private String resolutionNote;
    private Instant createdAt;
}
