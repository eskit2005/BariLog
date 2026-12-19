package com.barilog.controllers;

import com.barilog.dtos.request.IncidentRequest;
import com.barilog.dtos.request.IncidentResolveRequest;
import com.barilog.dtos.response.IncidentResponse;
import com.barilog.services.IncidentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Incident and Emergency Reporting (Feature 17).
 *
 *  - RESIDENT / SECURITY / MANAGER / ADMIN: report an incident and list incidents of their buildings
 *  - MANAGER / ADMIN: mark an incident of a managed building as resolved
 *
 * Alerts are not sent here; IncidentService publishes events for Feature 18.
 */
@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentService incidentService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY')")
    public ResponseEntity<List<IncidentResponse>> listIncidents() {
        return ResponseEntity.ok(incidentService.listIncidents());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY')")
    public ResponseEntity<IncidentResponse> reportIncident(@Valid @RequestBody IncidentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(incidentService.reportIncident(request));
    }

    @PatchMapping("/{id}/resolve")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<IncidentResponse> resolveIncident(@PathVariable Long id,
                                                            @Valid @RequestBody(required = false) IncidentResolveRequest request) {
        return ResponseEntity.ok(incidentService.resolveIncident(id, request));
    }
}
