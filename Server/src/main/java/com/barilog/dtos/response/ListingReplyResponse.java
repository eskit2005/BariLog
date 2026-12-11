package com.barilog.dtos.response;

import com.barilog.entities.ApplicationStatus;
import com.barilog.entities.TutorUniversity;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A tutor application, as seen by the resident who posted the request (and managers). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListingReplyResponse {
    private Long id;
    private Long responderId;
    private String responderName;
    private String responderUnit;
    private TutorUniversity university;
    private String message;
    private ApplicationStatus status;
    private Instant createdAt;
}
