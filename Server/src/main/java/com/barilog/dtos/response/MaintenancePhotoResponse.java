package com.barilog.dtos.response;

import java.time.Instant;

public record MaintenancePhotoResponse(
        Long id,
        String fileName,
        String contentType,
        Long fileSize,
        String uploadedByName,
        Instant createdAt
) {
}
