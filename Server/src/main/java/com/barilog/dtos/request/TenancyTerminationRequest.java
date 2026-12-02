package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDate;

@Data
public class TenancyTerminationRequest {

    private LocalDate terminationDate;

    @NotBlank(message = "Termination reason is required")
    private String terminationReason;

    private LocalDate moveOutInspectionDate;
    private String moveOutInspectionStatus;
    private String moveOutInspectionNotes;
}
