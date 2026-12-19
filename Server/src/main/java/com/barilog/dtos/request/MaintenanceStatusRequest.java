package com.barilog.dtos.request;

import com.barilog.entities.MaintenanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class MaintenanceStatusRequest {

    @NotNull(message = "The new status is required")
    private MaintenanceStatus status;

    @Size(max = 500, message = "Note must be at most 500 characters")
    private String note;

    /** Required when a manager assigns an OPEN or REOPENED ticket to a staff member. */
    private Long assignedToUserId;
}
