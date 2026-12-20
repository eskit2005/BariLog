package com.barilog.controllers;

import com.barilog.dtos.request.MaintenanceSlaRequest;
import com.barilog.dtos.request.MaintenanceStatusRequest;
import com.barilog.dtos.request.MaintenanceTicketRequest;
import com.barilog.dtos.response.MaintenancePhotoResponse;
import com.barilog.dtos.response.MaintenanceStaffResponse;
import com.barilog.dtos.response.MaintenanceTicketResponse;
import com.barilog.services.MaintenanceTicketService;
import com.barilog.services.MaintenanceTicketService.PhotoData;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * Maintenance Complaint and Ticketing System (Feature 09).
 *
 *  - RESIDENT:        raise tickets, see own tickets, close / reopen, add photos
 *  - MANAGER / ADMIN: see all tickets in managed buildings, assign staff, change status, add photos
 *  - STAFF:           see and update tickets assigned to them, add photos
 */
@RestController
@RequestMapping("/api/maintenance")
@RequiredArgsConstructor
public class MaintenanceController {

    private final MaintenanceTicketService ticketService;

    @GetMapping("/tickets")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<List<MaintenanceTicketResponse>> listTickets(
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @RequestParam(defaultValue = "false") boolean escalatedOnly) {
        return ResponseEntity.ok(ticketService.listTickets(overdueOnly, escalatedOnly));
    }

    @PostMapping("/tickets")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<MaintenanceTicketResponse> createTicket(@Valid @RequestBody MaintenanceTicketRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.createTicket(request));
    }

    @GetMapping("/tickets/{id}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<MaintenanceTicketResponse> getTicket(@PathVariable Long id) {
        return ResponseEntity.ok(ticketService.getTicket(id));
    }

    @PatchMapping("/tickets/{id}/status")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<MaintenanceTicketResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceStatusRequest request) {
        return ResponseEntity.ok(ticketService.updateStatus(id, request));
    }

    @PatchMapping("/tickets/{id}/sla")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<MaintenanceTicketResponse> updateSlaDeadline(
            @PathVariable Long id,
            @Valid @RequestBody MaintenanceSlaRequest request) {
        return ResponseEntity.ok(ticketService.updateSlaDeadline(id, request.getSlaDeadline()));
    }

    @PostMapping("/tickets/{id}/escalate")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<MaintenanceTicketResponse> escalateTicket(
            @PathVariable Long id,
            @RequestBody(required = false) MaintenanceSlaRequest request) {
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(ticketService.escalateTicket(id, note));
    }

    @PostMapping("/tickets/escalate-overdue")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<Map<String, Integer>> escalateOverdueCritical() {
        return ResponseEntity.ok(Map.of("escalated", ticketService.escalateOverdueCriticalForManager()));
    }

    @PostMapping(value = "/tickets/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<MaintenancePhotoResponse> addPhoto(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.addPhoto(id, file));
    }

    @GetMapping("/tickets/{id}/photos/{photoId}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN', 'STAFF')")
    public ResponseEntity<byte[]> getPhoto(
            @PathVariable Long id,
            @PathVariable Long photoId,
            @RequestParam(defaultValue = "true") boolean inline) {
        PhotoData photo = ticketService.getPhoto(id, photoId);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(photo.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .body(photo.data());
    }

    @DeleteMapping("/tickets/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<Void> deleteTicket(@PathVariable Long id) {
        ticketService.deleteTicket(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/staff")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<MaintenanceStaffResponse>> listStaff() {
        return ResponseEntity.ok(ticketService.listStaff());
    }
}
