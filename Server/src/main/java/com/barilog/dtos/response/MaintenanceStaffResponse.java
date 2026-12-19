package com.barilog.dtos.response;

/** A maintenance staff account that a manager can assign a ticket to. */
public record MaintenanceStaffResponse(
        Long id,
        String name,
        String specialization
) {
}
