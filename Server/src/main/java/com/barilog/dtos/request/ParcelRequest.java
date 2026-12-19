package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ParcelRequest {

    @NotNull(message = "Please choose the flat the parcel is for")
    private Long apartmentId;

    @NotBlank(message = "Courier or sender name is required")
    @Size(max = 120, message = "Courier name must be at most 120 characters")
    private String courierName;

    @Size(max = 255, message = "Description must be at most 255 characters")
    private String description;
}
