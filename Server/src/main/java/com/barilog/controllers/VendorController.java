package com.barilog.controllers;

import com.barilog.dtos.request.*;
import com.barilog.dtos.response.*;
import com.barilog.services.VendorService;
import com.barilog.services.VendorService.AttachmentFileData;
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

@RestController
@RequestMapping("/api/vendors")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
public class VendorController {

    private final VendorService vendorService;

    // ------------------------------------------------------------------
    // Vendor Directory
    // ------------------------------------------------------------------

    @GetMapping
    public ResponseEntity<List<VendorProfileResponse>> getVendors(
            @RequestParam Long buildingId,
            @RequestParam(required = false) Boolean approvedOnly,
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(vendorService.getVendors(buildingId, approvedOnly, specialty, search));
    }

    @GetMapping("/{id}")
    public ResponseEntity<VendorProfileResponse> getVendor(@PathVariable Long id) {
        return ResponseEntity.ok(vendorService.getVendor(id));
    }

    @PostMapping
    public ResponseEntity<VendorProfileResponse> createVendor(@Valid @RequestBody VendorProfileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorService.createVendor(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<VendorProfileResponse> updateVendor(
            @PathVariable Long id,
            @Valid @RequestBody VendorProfileRequest request) {
        return ResponseEntity.ok(vendorService.updateVendor(id, request));
    }

    // ------------------------------------------------------------------
    // Repair Jobs & Quotations
    // ------------------------------------------------------------------

    @GetMapping("/jobs")
    public ResponseEntity<List<RepairJobResponse>> getRepairJobs(@RequestParam Long buildingId) {
        return ResponseEntity.ok(vendorService.getRepairJobs(buildingId));
    }

    @PostMapping("/jobs")
    public ResponseEntity<RepairJobResponse> createRepairJob(@Valid @RequestBody RepairJobRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorService.createRepairJob(request));
    }

    @GetMapping("/quotations")
    public ResponseEntity<List<QuotationResponse>> getQuotations(
            @RequestParam Long buildingId,
            @RequestParam(required = false) Long repairJobId,
            @RequestParam(required = false) Long vendorId) {
        return ResponseEntity.ok(vendorService.getQuotations(buildingId, repairJobId, vendorId));
    }

    @GetMapping("/jobs/{jobId}/compare")
    public ResponseEntity<QuotationComparisonResponse> compareQuotations(@PathVariable Long jobId) {
        return ResponseEntity.ok(vendorService.compareQuotations(jobId));
    }

    @PostMapping("/quotations")
    public ResponseEntity<QuotationResponse> createQuotation(@Valid @RequestBody QuotationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorService.createQuotation(request));
    }

    @PostMapping(value = "/quotations/{id}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<QuotationResponse> uploadQuotationDocument(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(vendorService.uploadQuotationDocument(id, file));
    }

    @PostMapping("/quotations/{id}/award")
    public ResponseEntity<QuotationResponse> awardQuotation(
            @PathVariable Long id,
            @RequestBody(required = false) QuotationAwardRequest request) {
        return ResponseEntity.ok(vendorService.awardQuotation(id, request));
    }

    // ------------------------------------------------------------------
    // Vendor Invoices & Payment Receipts
    // ------------------------------------------------------------------

    @GetMapping("/invoices")
    public ResponseEntity<List<VendorInvoiceResponse>> getInvoices(
            @RequestParam Long buildingId,
            @RequestParam(required = false) Long vendorId) {
        return ResponseEntity.ok(vendorService.getInvoices(buildingId, vendorId));
    }

    @PostMapping("/invoices")
    public ResponseEntity<VendorInvoiceResponse> createInvoice(@Valid @RequestBody VendorInvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorService.createInvoice(request));
    }

    @PutMapping("/invoices/{id}")
    public ResponseEntity<VendorInvoiceResponse> updateInvoice(
            @PathVariable Long id,
            @Valid @RequestBody VendorInvoiceRequest request) {
        return ResponseEntity.ok(vendorService.updateInvoice(id, request));
    }

    @PostMapping(value = "/invoices/{id}/invoice-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VendorInvoiceResponse> uploadInvoiceDocument(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(vendorService.uploadInvoiceDocument(id, file));
    }

    @PostMapping(value = "/invoices/{id}/receipt-document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VendorInvoiceResponse> uploadReceiptDocument(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(vendorService.uploadReceiptDocument(id, file));
    }

    // ------------------------------------------------------------------
    // Equipment Warranty Records
    // ------------------------------------------------------------------

    @GetMapping("/warranties")
    public ResponseEntity<List<WarrantyRecordResponse>> getWarranties(
            @RequestParam Long buildingId,
            @RequestParam(required = false) Long vendorId) {
        return ResponseEntity.ok(vendorService.getWarranties(buildingId, vendorId));
    }

    @PostMapping("/warranties")
    public ResponseEntity<WarrantyRecordResponse> createWarranty(@Valid @RequestBody WarrantyRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(vendorService.createWarranty(request));
    }

    @PutMapping("/warranties/{id}")
    public ResponseEntity<WarrantyRecordResponse> updateWarranty(
            @PathVariable Long id,
            @Valid @RequestBody WarrantyRecordRequest request) {
        return ResponseEntity.ok(vendorService.updateWarranty(id, request));
    }

    @PostMapping(value = "/warranties/{id}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<WarrantyRecordResponse> uploadWarrantyDocument(
            @PathVariable Long id,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(vendorService.uploadWarrantyDocument(id, file));
    }

    // ------------------------------------------------------------------
    // Attachments (Preview / Download)
    // ------------------------------------------------------------------

    @GetMapping("/attachments/{attachmentId}/file")
    public ResponseEntity<byte[]> getAttachmentFile(
            @PathVariable Long attachmentId,
            @RequestParam(defaultValue = "false") boolean inline) {
        AttachmentFileData file = vendorService.getAttachmentFile(attachmentId);
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.data());
    }
}
