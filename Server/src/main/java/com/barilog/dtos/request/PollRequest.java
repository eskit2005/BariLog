package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/** Create a building poll (Feature 16). Building ID is required on create. */
@Data
public class PollRequest {

    private Long buildingId;

    @NotBlank(message = "Poll question is required")
    @Size(max = 300, message = "Poll question must be at most 300 characters")
    private String question;

    private List<String> options;

    @NotNull(message = "Set an end date for the poll")
    private Instant closesAt;
}
