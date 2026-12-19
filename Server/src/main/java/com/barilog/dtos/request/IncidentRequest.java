package com.barilog.dtos.request;

import com.barilog.entities.IncidentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class IncidentRequest {

    /** Required for SECURITY / MANAGER / ADMIN. Residents always report in their own building. */
    private Long buildingId;

    /** Optional flat in the building the incident is about. */
    private Long apartmentId;

    @NotNull(message = "Please choose the incident type")
    private IncidentType type;

    @NotBlank(message = "Please describe the incident")
    @Size(max = 500, message = "Description must be at most 500 characters")
    private String note;
}
