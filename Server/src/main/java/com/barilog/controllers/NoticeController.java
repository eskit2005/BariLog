package com.barilog.controllers;

import com.barilog.dtos.request.NoticeRequest;
import com.barilog.dtos.response.NoticeResponse;
import com.barilog.entities.NoticeCategory;
import com.barilog.services.NoticeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Notices, Polls, and Community Decisions (Feature 16) - Chunk 1: Notices.
 *
 *  - RESIDENT:        read building notices, mark them read.
 *  - MANAGER / ADMIN: publish, edit, archive and restore notices, see read counts.
 */
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<List<NoticeResponse>> listNotices(
            @RequestParam(required = false) Long buildingId,
            @RequestParam(required = false) NoticeCategory category,
            @RequestParam(required = false) Boolean includeArchived) {
        return ResponseEntity.ok(noticeService.listNotices(buildingId, category, includeArchived));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> getNotice(@PathVariable Long id) {
        return ResponseEntity.ok(noticeService.getNotice(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> createNotice(@Valid @RequestBody NoticeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noticeService.createNotice(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> updateNotice(
            @PathVariable Long id, @Valid @RequestBody NoticeRequest request) {
        return ResponseEntity.ok(noticeService.updateNotice(id, request));
    }

    @PatchMapping("/{id}/archive")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> archiveNotice(@PathVariable Long id) {
        return ResponseEntity.ok(noticeService.setArchived(id, true));
    }

    @PatchMapping("/{id}/restore")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> restoreNotice(@PathVariable Long id) {
        return ResponseEntity.ok(noticeService.setArchived(id, false));
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("hasAnyRole('RESIDENT', 'MANAGER', 'ADMIN')")
    public ResponseEntity<NoticeResponse> markRead(@PathVariable Long id) {
        return ResponseEntity.ok(noticeService.markRead(id));
    }
}
