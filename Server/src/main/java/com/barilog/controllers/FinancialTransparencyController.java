package com.barilog.controllers;

import com.barilog.dtos.request.FinancialRecordRequest;
import com.barilog.dtos.request.ReserveFundUpdateRequest;
import com.barilog.dtos.response.FinancialRecordResponse;
import com.barilog.dtos.response.FinancialTransparencyResponse;
import com.barilog.dtos.response.ReserveFundResponse;
import com.barilog.services.FinancialStatementExporter;
import com.barilog.services.FinancialTransparencyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/finance/transparency")
@RequiredArgsConstructor
public class FinancialTransparencyController {

    private final FinancialTransparencyService transparencyService;
    private final FinancialStatementExporter statementExporter;

    @GetMapping
    public ResponseEntity<FinancialTransparencyResponse> getDashboard(
            @RequestParam Long buildingId,
            @RequestParam(defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Integer year) {
        return ResponseEntity.ok(transparencyService.getDashboard(buildingId, period, month, year));
    }

    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam Long buildingId,
            @RequestParam(defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Integer year) {
        FinancialTransparencyResponse data = transparencyService.getDashboard(buildingId, period, month, year);
        byte[] csvBytes = statementExporter.exportCsv(data);
        String filename = buildFilename(data, "csv");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csvBytes);
    }

    @GetMapping("/export/pdf")
    public ResponseEntity<byte[]> exportPdf(
            @RequestParam Long buildingId,
            @RequestParam(defaultValue = "MONTHLY") String period,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Integer year) {
        FinancialTransparencyResponse data = transparencyService.getDashboard(buildingId, period, month, year);
        byte[] pdfBytes = statementExporter.exportPdf(data);
        String filename = buildFilename(data, "pdf");

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    @PostMapping("/records")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<FinancialRecordResponse> createRecord(@Valid @RequestBody FinancialRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(transparencyService.createApprovedRecord(request));
    }

    @DeleteMapping("/records/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<Void> deleteRecord(@PathVariable Long id) {
        transparencyService.deleteRecord(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/reserves")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<ReserveFundResponse> updateReserves(@Valid @RequestBody ReserveFundUpdateRequest request) {
        return ResponseEntity.ok(transparencyService.updateReserveFunds(request));
    }

    private String buildFilename(FinancialTransparencyResponse data, String ext) {
        String slug = data.periodLabel().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return "barilog-financial-statement-" + data.buildingId() + "-" + slug + "." + ext;
    }
}
