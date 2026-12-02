package com.barilog.dtos.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class GuestPassDecisionRequest {

    @NotNull(message = "Decision is required (true = approve, false = deny)")
    private Boolean approve;

    @Size(max = 255, message = "Note must be at most 255 characters")
    private String note;
}
