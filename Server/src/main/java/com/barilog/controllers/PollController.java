package com.barilog.controllers;

import com.barilog.dtos.request.PollRequest;
import com.barilog.dtos.request.PollVoteRequest;
import com.barilog.dtos.response.PollResponse;
import com.barilog.services.PollService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 2: Polls.
 *
 *  - RESIDENT:        list building polls, vote once, see results after close.
 *  - MANAGER / ADMIN: create polls and always see results.
 */
@RestController
@RequestMapping("/api/polls")
@RequiredArgsConstructor
public class PollController {

    private final PollService pollService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<PollResponse>> listPolls(@RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(pollService.listPolls(buildingId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<PollResponse> getPoll(@PathVariable Long id) {
        return ResponseEntity.ok(pollService.getPoll(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<PollResponse> createPoll(@Valid @RequestBody PollRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pollService.createPoll(request));
    }

    @PostMapping("/{id}/vote")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<PollResponse> vote(
            @PathVariable Long id, @Valid @RequestBody PollVoteRequest request) {
        return ResponseEntity.ok(pollService.vote(id, request));
    }
}
