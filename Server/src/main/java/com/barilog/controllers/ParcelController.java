package com.barilog.controllers;

import com.barilog.dtos.request.ParcelCollectRequest;
import com.barilog.dtos.request.ParcelRequest;
import com.barilog.dtos.response.ParcelResponse;
import com.barilog.dtos.response.ParcelUnitResponse;
import com.barilog.services.ParcelService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Parcel Register (Feature 15): parcels logged at the gate and collected by residents.
 *
 *  - RESIDENT:        list own parcels, sees the pickup code while a parcel is waiting
 *  - MANAGER / ADMIN: read-only list of parcels in managed buildings (no codes)
 *  - SECURITY:        list flats in assigned buildings, log a parcel, enter a pickup code to hand it over
 */
@RestController
@RequestMapping("/api/parcels")
@RequiredArgsConstructor
public class ParcelController {

    private final ParcelService parcelService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY')")
    public ResponseEntity<List<ParcelResponse>> listParcels() {
        return ResponseEntity.ok(parcelService.listParcels());
    }

    @GetMapping("/units")
    @PreAuthorize("hasRole('SECURITY')")
    public ResponseEntity<List<ParcelUnitResponse>> listUnits() {
        return ResponseEntity.ok(parcelService.listUnits());
    }

    @PostMapping
    @PreAuthorize("hasRole('SECURITY')")
    public ResponseEntity<ParcelResponse> logParcel(@Valid @RequestBody ParcelRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcelService.logParcel(request));
    }

    @PostMapping("/collect")
    @PreAuthorize("hasRole('SECURITY')")
    public ResponseEntity<ParcelResponse> collectParcel(@Valid @RequestBody ParcelCollectRequest request) {
        return ResponseEntity.ok(parcelService.collectParcel(request));
    }
}
