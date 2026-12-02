package com.barilog.controllers;

import com.barilog.dtos.request.InspectionScheduleRequest;
import com.barilog.dtos.request.ResidentProfileRequest;
import com.barilog.dtos.request.TenancyAgreementRequest;
import com.barilog.dtos.request.TenancyTerminationRequest;
import com.barilog.dtos.response.ResidentProfileResponse;
import com.barilog.dtos.response.TenancyAgreementResponse;
import com.barilog.entities.TenancyStatus;
import com.barilog.services.ResidencyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ResidentController {

    private final ResidencyService residencyService;

    // -------------------------------------------------------------------------
    // Resident Personal Profiles
    // -------------------------------------------------------------------------

    @PostMapping("/residents")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<ResidentProfileResponse> createResidentProfile(@Valid @RequestBody ResidentProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(residencyService.createResidentProfile(request));
    }

    @GetMapping("/residents")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<ResidentProfileResponse>> getResidentProfiles(
            @RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(residencyService.getResidentProfiles(buildingId));
    }

    @GetMapping("/residents/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<ResidentProfileResponse> getResidentProfile(@PathVariable Long id) {
        return ResponseEntity.ok(residencyService.getResidentProfile(id));
    }

    @PutMapping("/residents/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<ResidentProfileResponse> updateResidentProfile(
            @PathVariable Long id,
            @Valid @RequestBody ResidentProfileRequest request) {
        return ResponseEntity.ok(residencyService.updateResidentProfile(id, request));
    }

    // -------------------------------------------------------------------------
    // Tenancy Agreements & Lifecycle
    // -------------------------------------------------------------------------

    @PostMapping("/tenancies")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<TenancyAgreementResponse> createTenancy(@Valid @RequestBody TenancyAgreementRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(residencyService.createTenancy(request));
    }

    @GetMapping("/tenancies")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<TenancyAgreementResponse>> getTenancies(
            @RequestParam(required = false) Long buildingId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) Long residentProfileId,
            @RequestParam(required = false) TenancyStatus status) {
        return ResponseEntity.ok(residencyService.getTenancies(buildingId, apartmentId, residentProfileId, status));
    }

    @GetMapping("/tenancies/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<TenancyAgreementResponse> getTenancy(@PathVariable Long id) {
        return ResponseEntity.ok(residencyService.getTenancy(id));
    }

    @PutMapping("/tenancies/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<TenancyAgreementResponse> updateTenancy(
            @PathVariable Long id,
            @Valid @RequestBody TenancyAgreementRequest request) {
        return ResponseEntity.ok(residencyService.updateTenancy(id, request));
    }

    @PatchMapping("/tenancies/{id}/inspections")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<TenancyAgreementResponse> scheduleInspections(
            @PathVariable Long id,
            @Valid @RequestBody InspectionScheduleRequest request) {
        return ResponseEntity.ok(residencyService.scheduleInspections(id, request));
    }

    @PostMapping("/tenancies/{id}/terminate")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<TenancyAgreementResponse> terminateTenancy(
            @PathVariable Long id,
            @Valid @RequestBody TenancyTerminationRequest request) {
        return ResponseEntity.ok(residencyService.terminateTenancy(id, request));
    }
}
