package com.barilog.controllers;

import com.barilog.dtos.request.OnlinePaymentRequest;
import com.barilog.dtos.request.RecordPaymentRequest;
import com.barilog.dtos.request.VerifyPaymentRequest;
import com.barilog.dtos.response.BillPaymentResponse;
import com.barilog.entities.PaymentMethod;
import com.barilog.services.BillPaymentService;
import com.barilog.services.BillPaymentService.ReceiptFile;
import com.barilog.services.BillPaymentService.SlipFile;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BillPaymentController {

    private final BillPaymentService billPaymentService;

    @PostMapping("/service-charges/{id}/pay-online")
    public ResponseEntity<BillPaymentResponse> payOnline(
            @PathVariable Long id,
            @RequestBody(required = false) OnlinePaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billPaymentService.payOnline(id, request));
    }

    @PostMapping(value = "/service-charges/{id}/manual-payment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BillPaymentResponse> submitManualPayment(
            @PathVariable Long id,
            @RequestParam PaymentMethod paymentMethod,
            @RequestParam(required = false) String transactionReference,
            @RequestParam(required = false) String notes,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billPaymentService.submitManualPayment(id, paymentMethod, transactionReference, notes, file));
    }

    @PostMapping("/service-charges/{id}/record-payment")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<BillPaymentResponse> recordOfflinePayment(
            @PathVariable Long id,
            @RequestBody(required = false) RecordPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billPaymentService.recordOfflinePayment(id, request));
    }

    @GetMapping("/payments/pending")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<List<BillPaymentResponse>> getPendingPayments(@RequestParam Long buildingId) {
        return ResponseEntity.ok(billPaymentService.getPendingPayments(buildingId));
    }

    @PatchMapping("/payments/{paymentId}/verify")
    @PreAuthorize("hasAnyRole('MANAGER', 'ADMIN')")
    public ResponseEntity<BillPaymentResponse> verifyPayment(
            @PathVariable Long paymentId,
            @RequestBody VerifyPaymentRequest request) {
        return ResponseEntity.ok(billPaymentService.verifyPayment(paymentId, request));
    }

    @GetMapping("/payments/{paymentId}/slip")
    public ResponseEntity<byte[]> downloadSlip(@PathVariable Long paymentId) {
        SlipFile slip = billPaymentService.getSlip(paymentId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + slip.fileName() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(slip.contentType()))
                .body(slip.data());
    }

    @GetMapping("/payments/{paymentId}/receipt/pdf")
    public ResponseEntity<byte[]> downloadReceiptPdf(@PathVariable Long paymentId) {
        ReceiptFile receipt = billPaymentService.exportReceiptPdf(paymentId);
        return pdfResponse(receipt);
    }

    @GetMapping("/service-charges/{id}/receipt/pdf")
    public ResponseEntity<byte[]> downloadReceiptPdfForCharge(@PathVariable Long id) {
        ReceiptFile receipt = billPaymentService.exportReceiptPdfForCharge(id);
        return pdfResponse(receipt);
    }

    private ResponseEntity<byte[]> pdfResponse(ReceiptFile receipt) {
        String filename = "barilog-receipt-" + receipt.receiptNumber() + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(receipt.pdfBytes());
    }
}
