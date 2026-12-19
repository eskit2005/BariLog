package com.barilog.dtos.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class IncidentResolveRequest {

    @Size(max = 500, message = "Resolution note must be at most 500 characters")
    private String resolutionNote;
}
