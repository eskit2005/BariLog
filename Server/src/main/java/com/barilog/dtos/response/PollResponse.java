package com.barilog.dtos.response;

import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
public class PollResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private String question;
    private List<PollOptionResponse> options;
    private Instant closesAt;
    private boolean closed;
    private boolean resultsVisible;
    private Long myVoteOptionId;
    private Long totalVotes;
    private String createdByName;
    private Instant createdAt;
    private Instant updatedAt;
}
