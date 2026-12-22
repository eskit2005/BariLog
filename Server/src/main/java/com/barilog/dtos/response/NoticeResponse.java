package com.barilog.dtos.response;

import com.barilog.entities.NoticeCategory;
import lombok.Data;

import java.time.Instant;

@Data
public class NoticeResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private String title;
    private String body;
    private NoticeCategory category;
    private Instant expiresAt;
    private Boolean archived;
    private Boolean expired;
    private Boolean read;
    private long readCount;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
