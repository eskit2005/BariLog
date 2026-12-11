package com.barilog.dtos.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ListingModerationRequest {

    @Size(max = 255, message = "Note must be at most 255 characters")
    private String note;
}
