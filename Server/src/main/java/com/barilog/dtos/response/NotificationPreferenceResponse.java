package com.barilog.dtos.response;

import java.time.Instant;

public record NotificationPreferenceResponse(
        boolean unpaidBills,
        boolean upcomingMaintenance,
        boolean bookingConfirmations,
        boolean visitorArrivals,
        boolean unresolvedComplaints,
        boolean emailDigest,
        Instant updatedAt
) {
}
