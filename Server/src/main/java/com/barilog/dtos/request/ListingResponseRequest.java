package com.barilog.dtos.request;

import com.barilog.entities.TutorUniversity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** A resident applying to tutor for a tutoring request. */
@Data
public class ListingResponseRequest {

    @NotNull(message = "Select your university")
    private TutorUniversity university;

    @NotBlank(message = "Please write a short message")
    @Size(max = 500, message = "Message must be at most 500 characters")
    private String message;
}
