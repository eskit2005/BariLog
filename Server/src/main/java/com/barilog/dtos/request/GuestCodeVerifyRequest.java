package com.barilog.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class GuestCodeVerifyRequest {

    @NotBlank(message = "Access code is required")
    @Pattern(regexp = "\\d{3}", message = "Access code must be exactly 3 digits")
    private String code;
}
