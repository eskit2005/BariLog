package com.barilog.controllers;

import com.barilog.dtos.request.DocumentUpdateRequest;
import com.barilog.dtos.response.DocumentCategoryResponse;
import com.barilog.dtos.response.DocumentResponse;
import com.barilog.entities.DocumentPermission;
import com.barilog.services.DocumentService;
import com.barilog.services.DocumentService.DocumentFileData;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * Feature 03: Digital Document Repository (Controller layer).
 *
 *  - MANAGER / ADMIN: upload, edit, archive, restore, expiry reminders
 *  - RESIDENT:        list, preview and download Public documents of their building
 */
@RestController
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;

    @GetMapping("/api/document-categories")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'RESIDENT')")
    public ResponseEntity<List<DocumentCategoryResponse>> listCategories() {
        return ResponseEntity.ok(documentService.listCategories());
    }

    @GetMapping("/api/documents")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'RESIDENT')")
    public ResponseEntity<List<DocumentResponse>> listDocuments(
            @RequestParam Long buildingId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(documentService.listDocuments(buildingId, categoryId, search, includeArchived));
    }

    @PostMapping(value = "/api/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DocumentResponse> upload(
            @RequestParam Long buildingId,
            @RequestParam String title,
            @RequestParam(required = false) String description,
            @RequestParam Long categoryId,
            @RequestParam DocumentPermission accessLevel,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                documentService.upload(buildingId, title, description, categoryId, accessLevel, expiryDate, file));
    }

    @PutMapping("/api/documents/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DocumentResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody DocumentUpdateRequest request) {
        return ResponseEntity.ok(documentService.update(id, request));
    }

    @PatchMapping("/api/documents/{id}/archive")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DocumentResponse> archive(@PathVariable Long id) {
        return ResponseEntity.ok(documentService.setArchived(id, true));
    }

    @PatchMapping("/api/documents/{id}/restore")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<DocumentResponse> restore(@PathVariable Long id) {
        return ResponseEntity.ok(documentService.setArchived(id, false));
    }

    /** inline=true opens the file in the browser (preview); false downloads it. */
    @GetMapping("/api/documents/{id}/file")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN', 'RESIDENT')")
    public ResponseEntity<byte[]> getFile(@PathVariable Long id,
                                          @RequestParam(defaultValue = "false") boolean inline) {
        DocumentFileData file = documentService.getFile(id);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.data());
    }

    @GetMapping("/api/documents/expiring")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<DocumentResponse>> expiring(@RequestParam Long buildingId,
                                                           @RequestParam(defaultValue = "30") Integer days) {
        return ResponseEntity.ok(documentService.expiringDocuments(buildingId, days));
    }
}
