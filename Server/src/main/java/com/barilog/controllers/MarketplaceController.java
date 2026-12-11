package com.barilog.controllers;

import com.barilog.dtos.request.ListingModerationRequest;
import com.barilog.dtos.request.ListingResponseRequest;
import com.barilog.dtos.request.MarketplaceListingRequest;
import com.barilog.dtos.response.ListingReplyResponse;
import com.barilog.dtos.response.MarketplaceActivityResponse;
import com.barilog.dtos.response.MarketplaceListingResponse;
import com.barilog.entities.ListingCategory;
import com.barilog.services.MarketplaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Resident Community Marketplace (Controller layer).
 *
 *  - RESIDENT:        browse, post tutoring requests / furniture items, apply as tutor, book furniture,
 *                     cancel bookings, close own listings, read applications to own tutoring requests
 *  - MANAGER / ADMIN: browse all listings of managed buildings, read applications, hide / restore
 */
@RestController
@RequestMapping("/api/marketplace")
@RequiredArgsConstructor
public class MarketplaceController {

    private final MarketplaceService marketplaceService;

    @GetMapping("/class-levels")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<String>> classLevels() {
        return ResponseEntity.ok(marketplaceService.classLevels());
    }

    @GetMapping("/listings")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<MarketplaceListingResponse>> listListings(
            @RequestParam Long buildingId,
            @RequestParam(required = false) ListingCategory category,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean mine) {
        return ResponseEntity.ok(marketplaceService.listListings(buildingId, category, search, mine));
    }

    @PostMapping("/listings")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> createListing(@Valid @RequestBody MarketplaceListingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.createListing(request));
    }

    // ----------------------------- Tutoring -----------------------------

    @PostMapping("/listings/{id}/applications")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> applyAsTutor(@PathVariable Long id,
                                                                   @Valid @RequestBody ListingResponseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(marketplaceService.applyAsTutor(id, request));
    }

    @GetMapping("/listings/{id}/applications")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<ListingReplyResponse>> listApplications(@PathVariable Long id) {
        return ResponseEntity.ok(marketplaceService.listApplications(id));
    }

    @PatchMapping("/listings/{id}/applications/{applicationId}/select")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> selectTutor(@PathVariable Long id, @PathVariable Long applicationId) {
        return ResponseEntity.ok(marketplaceService.selectTutor(id, applicationId));
    }

    /** Recent events on my items (applications received, bookings, selection results) for the notification count. */
    @GetMapping("/my-activity")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<List<MarketplaceActivityResponse>> myActivity() {
        return ResponseEntity.ok(marketplaceService.myActivity());
    }

    // ----------------------------- Furniture -----------------------------

    @PatchMapping("/listings/{id}/book")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> book(@PathVariable Long id) {
        return ResponseEntity.ok(marketplaceService.book(id));
    }

    @PatchMapping("/listings/{id}/cancel-booking")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> cancelBooking(@PathVariable Long id) {
        return ResponseEntity.ok(marketplaceService.cancelBooking(id));
    }

    // ----------------------------- Owner / Manager -----------------------------

    @PatchMapping("/listings/{id}/close")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MarketplaceListingResponse> closeListing(@PathVariable Long id) {
        return ResponseEntity.ok(marketplaceService.closeListing(id));
    }

    @PatchMapping("/listings/{id}/hide")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<MarketplaceListingResponse> hideListing(@PathVariable Long id,
                                                                  @Valid @RequestBody(required = false) ListingModerationRequest request) {
        return ResponseEntity.ok(marketplaceService.hideListing(id, request));
    }

    @PatchMapping("/listings/{id}/restore")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<MarketplaceListingResponse> restoreListing(@PathVariable Long id) {
        return ResponseEntity.ok(marketplaceService.restoreListing(id));
    }
}
