package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ParcelCollectRequest {

    @NotBlank(message = "Pickup code is required")
    @Pattern(regexp = "\\d{4}", message = "Enter the 4-digit pickup code")
    private String code;
}
