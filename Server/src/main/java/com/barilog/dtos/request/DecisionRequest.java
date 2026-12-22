package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

/** Create or update AGM minutes and a binding resolution (Feature 16). */
@Data
public class DecisionRequest {

    private Long buildingId;

    @NotBlank(message = "Decision title is required")
    @Size(max = 150, message = "Decision title must be at most 150 characters")
    private String title;

    @NotNull(message = "Meeting date is required")
    private LocalDate meetingDate;

    @NotBlank(message = "AGM minutes are required")
    @Size(max = 20000, message = "AGM minutes must be at most 20000 characters")
    private String minutes;

    @NotBlank(message = "Resolution is required")
    @Size(max = 10000, message = "Resolution must be at most 10000 characters")
    private String resolution;
}
