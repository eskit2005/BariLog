package com.barilog.dtos.response;

import com.barilog.entities.DocumentPermission;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
public class DocumentResponse {
    private Long id;
    private Long buildingId;
    private String title;
    private String description;
    private Long categoryId;
    private String categoryName;
    private DocumentPermission accessLevel;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private LocalDate expiryDate;
    /** Days until expiry (negative once expired); null when there is no expiry date */
    private Long daysUntilExpiry;
    private boolean expired;
    private boolean archived;
    private String uploadedByName;
    private Instant createdAt;
    private Instant updatedAt;
}
