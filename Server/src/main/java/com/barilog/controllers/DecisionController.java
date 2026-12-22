package com.barilog.controllers;

import com.barilog.dtos.request.DecisionRequest;
import com.barilog.dtos.response.DecisionResponse;
import com.barilog.services.DecisionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 3: AGM Minutes and Resolutions.
 *
 *  - RESIDENT:        view building minutes/resolutions, confirm they read them.
 *  - MANAGER / ADMIN: record and edit minutes/resolutions, see confirmation counts.
 */
@RestController
@RequestMapping("/api/decisions")
@RequiredArgsConstructor
public class DecisionController {

    private final DecisionService decisionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<DecisionResponse>> listDecisions(
            @RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(decisionService.listDecisions(buildingId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<DecisionResponse> getDecision(@PathVariable Long id) {
        return ResponseEntity.ok(decisionService.getDecision(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DecisionResponse> createDecision(@Valid @RequestBody DecisionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(decisionService.createDecision(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DecisionResponse> updateDecision(
            @PathVariable Long id, @Valid @RequestBody DecisionRequest request) {
        return ResponseEntity.ok(decisionService.updateDecision(id, request));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<DecisionResponse> markRead(@PathVariable Long id) {
        return ResponseEntity.ok(decisionService.markRead(id));
    }
}
