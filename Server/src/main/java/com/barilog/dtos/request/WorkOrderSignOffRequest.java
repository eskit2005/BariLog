package com.barilog.dtos.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WorkOrderSignOffRequest(
        @Size(max = 2000, message = "completionNotes must be 2000 characters or fewer")
        String completionNotes,
        @Valid
        List<ChecklistResultUpdateRequest.ChecklistItemResultInput> results
) {}
