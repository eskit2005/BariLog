package com.barilog.dtos.request;

import com.barilog.entities.MaintenanceCategory;
import com.barilog.entities.MaintenanceLocationType;
import com.barilog.entities.MaintenancePriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MaintenanceTicketRequest {

    /** Required for a common-area ticket; optional for a flat ticket (taken from the resident's flat). */
    private Long buildingId;

    @NotNull(message = "Choose a complaint category")
    private MaintenanceCategory category;

    @NotNull(message = "Choose flat or common area")
    private MaintenanceLocationType locationType;

    @Size(max = 200, message = "Location details must be at most 200 characters")
    private String locationDetails;

    @NotBlank(message = "Describe the problem")
    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    @NotNull(message = "Choose a priority")
    private MaintenancePriority priority;
}
