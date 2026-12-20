package com.barilog.dtos.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.Instant;

@Data
public class MaintenanceSlaRequest {

    private Instant slaDeadline;

    @Size(max = 500, message = "Escalation note must be at most 500 characters")
    private String note;
}
