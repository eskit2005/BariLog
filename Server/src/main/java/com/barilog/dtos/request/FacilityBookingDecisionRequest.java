package com.barilog.dtos.request;

import com.barilog.entities.FacilityBookingStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Manager decision on a pending facility booking: APPROVED or REJECTED. */
@Data
public class FacilityBookingDecisionRequest {

    @NotNull(message = "Choose APPROVED or REJECTED")
    private FacilityBookingStatus status;

    @Size(max = 255, message = "Note must be at most 255 characters")
    private String note;
}
