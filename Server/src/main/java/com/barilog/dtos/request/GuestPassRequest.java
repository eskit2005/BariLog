package com.barilog.dtos.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
public class GuestPassRequest {

    // Optional: needed only when the resident lives in more than one flat
    private Long apartmentId;

    @NotBlank(message = "Guest name is required")
    @Size(max = 150, message = "Guest name must be at most 150 characters")
    private String guestName;

    @NotNull(message = "Number of persons is required")
    @Min(value = 1, message = "At least 1 person is required")
    @Max(value = 20, message = "At most 20 persons per pass")
    private Integer numberOfGuests;

    @NotNull(message = "Visit date is required")
    private LocalDate visitDate;

    @Size(max = 20, message = "Expected time must be at most 20 characters")
    private String expectedTime;
}
