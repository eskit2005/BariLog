package com.barilog.dtos.request;

import com.barilog.entities.ChecklistItemResultStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChecklistResultUpdateRequest(
        @NotEmpty(message = "At least one checklist result is required")
        @Valid
        List<ChecklistItemResultInput> results
) {
    public record ChecklistItemResultInput(
            @NotNull(message = "resultId is required") Long resultId,
            @NotNull(message = "resultStatus is required") ChecklistItemResultStatus resultStatus,
            @Size(max = 500, message = "notes must be 500 characters or fewer") String notes
    ) {}
}
