package com.barilog.dtos.response;

import com.barilog.entities.MaintenanceCategory;
import com.barilog.entities.MaintenanceLocationType;
import com.barilog.entities.MaintenancePriority;
import com.barilog.entities.MaintenanceStatus;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
public class MaintenanceTicketResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private Long apartmentId;
    private String unitNumber;
    private Integer floorNumber;
    private MaintenanceLocationType locationType;
    private String locationDetails;
    private MaintenanceCategory category;
    private String description;
    private MaintenancePriority priority;
    private MaintenanceStatus status;
    private String statusNote;
    private Long raisedById;
    private String raisedByName;
    private Long assignedToId;
    private String assignedToName;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant resolvedAt;
    private Instant closedAt;
    private String closedByName;
    private Instant reopenedAt;
    private Integer reopenedCount;
    private Instant slaDeadline;
    private Instant assignedAt;
    private Boolean escalated;
    private Instant escalatedAt;
    private Integer escalationLevel;
    private String escalationNote;
    private boolean overdue;
    private Long slaHoursRemaining;
    private List<MaintenancePhotoResponse> photos;
}
