package com.barilog.dtos.request;

import com.barilog.entities.NoticeCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.Instant;

/** Create or update a building notice (Feature 16). Building ID is required on create. */
@Data
public class NoticeRequest {

    private Long buildingId;

    @NotBlank(message = "Notice title is required")
    @Size(max = 150, message = "Notice title must be at most 150 characters")
    private String title;

    @NotBlank(message = "Notice body is required")
    @Size(max = 5000, message = "Notice body must be at most 5000 characters")
    private String body;

    @NotNull(message = "Choose a notice category")
    private NoticeCategory category;

    private Instant expiresAt;
}
