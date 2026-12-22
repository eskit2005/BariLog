package com.barilog.dtos.response;

import lombok.Data;

@Data
public class PollOptionResponse {
    private Long id;
    private String label;
    private Long voteCount;
}
