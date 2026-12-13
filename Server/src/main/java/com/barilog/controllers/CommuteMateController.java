package com.barilog.controllers;

import com.barilog.dtos.request.BookSeatRequest;
import com.barilog.dtos.request.CarpoolRideRequest;
import com.barilog.dtos.request.RideModerationRequest;
import com.barilog.dtos.response.CarpoolRideResponse;
import com.barilog.dtos.response.CommuteActivityResponse;
import com.barilog.services.CommuteMateService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * CommuteMate (Controller layer): resident carpooling.
 *
 *  - RESIDENT:        post a ride for any future date, start / end / cancel own ride, book / cancel a seat, notifications
 *  - MANAGER / ADMIN: view rides of managed buildings (with passengers), hide / restore,
 *                     confirm a finished trip (Done), notifications
 */
@RestController
@RequestMapping("/api/commutemate")
@RequiredArgsConstructor
public class CommuteMateController {

    private final CommuteMateService commuteMateService;

    @GetMapping("/rides")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<CarpoolRideResponse>> listRides(@RequestParam Long buildingId) {
        return ResponseEntity.ok(commuteMateService.listRides(buildingId));
    }

    @PostMapping("/rides")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> postRide(@Valid @RequestBody CarpoolRideRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commuteMateService.postRide(request));
    }

    @PatchMapping("/rides/{id}/cancel")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> cancelRide(@PathVariable Long id) {
        return ResponseEntity.ok(commuteMateService.cancelRide(id));
    }

    @PatchMapping("/rides/{id}/start")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> startRide(@PathVariable Long id) {
        return ResponseEntity.ok(commuteMateService.startRide(id));
    }

    @PatchMapping("/rides/{id}/end")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> endRide(@PathVariable Long id) {
        return ResponseEntity.ok(commuteMateService.endRide(id));
    }

    @PatchMapping("/rides/{id}/complete")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<Void> completeRide(@PathVariable Long id) {
        commuteMateService.completeRide(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/rides/{id}/book")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> bookSeat(@PathVariable Long id, @Valid @RequestBody BookSeatRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(commuteMateService.bookSeat(id, request));
    }

    @PatchMapping("/rides/{id}/cancel-booking")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<CarpoolRideResponse> cancelBooking(@PathVariable Long id) {
        return ResponseEntity.ok(commuteMateService.cancelBooking(id));
    }

    @PatchMapping("/rides/{id}/hide")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<CarpoolRideResponse> hideRide(@PathVariable Long id,
                                                        @Valid @RequestBody(required = false) RideModerationRequest request) {
        return ResponseEntity.ok(commuteMateService.hideRide(id, request));
    }

    @PatchMapping("/rides/{id}/restore")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<CarpoolRideResponse> restoreRide(@PathVariable Long id) {
        return ResponseEntity.ok(commuteMateService.restoreRide(id));
    }

    @GetMapping("/my-activity")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<CommuteActivityResponse>> myActivity() {
        return ResponseEntity.ok(commuteMateService.myActivity());
    }
}
