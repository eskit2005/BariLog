package com.barilog.dtos.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** Cast a resident's vote on a poll (Feature 16). */
@Data
public class PollVoteRequest {

    @NotNull(message = "Choose a poll option")
    private Long optionId;
}
