package com.barilog.controllers;

import com.barilog.dtos.request.FacilityBookingDecisionRequest;
import com.barilog.dtos.request.FacilityBookingRequest;
import com.barilog.dtos.request.FacilityRequest;
import com.barilog.dtos.response.FacilityAvailabilityResponse;
import com.barilog.dtos.response.FacilityBookingResponse;
import com.barilog.dtos.response.FacilityResponse;
import com.barilog.services.SharedFacilityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Shared Facility Booking (Feature 13).
 *
 *  - RESIDENT:        browse facilities, check availability, book and cancel own bookings.
 *  - MANAGER / ADMIN: manage facilities, review and approve/reject bookings.
 */
@RestController
@RequestMapping("/api/facilities")
@RequiredArgsConstructor
public class SharedFacilityController {

    private final SharedFacilityService facilityService;

    // ----------------------------- Facilities -----------------------------

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<FacilityResponse>> listFacilities(@RequestParam(required = false) Long buildingId) {
        return ResponseEntity.ok(facilityService.listFacilities(buildingId));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityResponse> createFacility(@Valid @RequestBody FacilityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createFacility(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityResponse> updateFacility(
            @PathVariable Long id, @Valid @RequestBody FacilityRequest request) {
        return ResponseEntity.ok(facilityService.updateFacility(id, request));
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityResponse> setFacilityActive(
            @PathVariable Long id, @RequestParam boolean active) {
        return ResponseEntity.ok(facilityService.setFacilityActive(id, active));
    }

    @GetMapping("/{id}/availability")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityAvailabilityResponse> getAvailability(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(facilityService.getAvailability(id, from, to));
    }

    // ----------------------------- Bookings -------------------------------

    @GetMapping("/bookings")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<FacilityBookingResponse>> listBookings(
            @RequestParam(required = false) Long facilityId) {
        return ResponseEntity.ok(facilityService.listBookings(facilityId));
    }

    @GetMapping("/bookings/{id}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityBookingResponse> getBooking(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.getBooking(id));
    }

    @PostMapping("/bookings")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<FacilityBookingResponse> createBooking(@Valid @RequestBody FacilityBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(facilityService.createBooking(request));
    }

    @PatchMapping("/bookings/{id}/decision")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityBookingResponse> decideBooking(
            @PathVariable Long id, @Valid @RequestBody FacilityBookingDecisionRequest request) {
        return ResponseEntity.ok(facilityService.decideBooking(id, request));
    }

    @PatchMapping("/bookings/{id}/cancel")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<FacilityBookingResponse> cancelBooking(@PathVariable Long id) {
        return ResponseEntity.ok(facilityService.cancelBooking(id));
    }
}
