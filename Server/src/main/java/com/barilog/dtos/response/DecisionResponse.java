package com.barilog.dtos.response;

import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
public class DecisionResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private String title;
    private LocalDate meetingDate;
    private String minutes;
    private String resolution;
    private Boolean read;
    private long readCount;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
