package com.barilog.controllers;

import com.barilog.dtos.request.GuestCodeVerifyRequest;
import com.barilog.dtos.request.GuestPassDecisionRequest;
import com.barilog.dtos.request.GuestPassRequest;
import com.barilog.dtos.response.GuestPassResponse;
import com.barilog.dtos.response.GuestVerificationResponse;
import com.barilog.services.GuestPassService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Guest Ashbe (Controller layer): visitor pre-approval and gate entry.
 *
 *  - RESIDENT:        request a pass, list own passes, cancel
 *  - MANAGER / ADMIN: list passes for managed buildings, approve or deny
 *  - SECURITY:        list passes for assigned buildings (no codes), enter a guest's code to verify and check in
 */
@RestController
@RequestMapping("/api/guest-passes")
@RequiredArgsConstructor
public class GuestPassController {

    private final GuestPassService guestPassService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'SECURITY')")
    public ResponseEntity<List<GuestPassResponse>> listPasses() {
        return ResponseEntity.ok(guestPassService.listPasses());
    }

    @PostMapping
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<GuestPassResponse> createRequest(@Valid @RequestBody GuestPassRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(guestPassService.createRequest(request));
    }

    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<GuestPassResponse> decide(@PathVariable Long id,
                                                    @Valid @RequestBody GuestPassDecisionRequest request) {
        return ResponseEntity.ok(guestPassService.decide(id, request));
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<GuestPassResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(guestPassService.cancel(id));
    }

    @PostMapping("/verify")
    @PreAuthorize("hasRole('SECURITY')")
    public ResponseEntity<GuestVerificationResponse> verifyAndCheckIn(@Valid @RequestBody GuestCodeVerifyRequest request) {
        return ResponseEntity.ok(guestPassService.verifyAndCheckIn(request));
    }
}
