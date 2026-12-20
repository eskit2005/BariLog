package com.barilog.dtos.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NotificationPreferenceRequest {

    @NotNull(message = "unpaidBills preference is required")
    private Boolean unpaidBills;

    @NotNull(message = "upcomingMaintenance preference is required")
    private Boolean upcomingMaintenance;

    @NotNull(message = "bookingConfirmations preference is required")
    private Boolean bookingConfirmations;

    @NotNull(message = "visitorArrivals preference is required")
    private Boolean visitorArrivals;

    @NotNull(message = "unresolvedComplaints preference is required")
    private Boolean unresolvedComplaints;

    @NotNull(message = "emailDigest preference is required")
    private Boolean emailDigest;
}
