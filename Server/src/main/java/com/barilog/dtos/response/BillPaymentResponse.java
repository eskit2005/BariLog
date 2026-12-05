package com.barilog.dtos.response;

import com.barilog.entities.PaymentMethod;
import com.barilog.entities.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record BillPaymentResponse(
        Long id,
        Long serviceChargeId,
        String invoiceNumber,
        String unitNumber,
        Long buildingId,
        LocalDate billingMonth,
        PaymentMethod paymentMethod,
        BigDecimal amount,
        PaymentStatus status,
        String transactionReference,
        boolean hasSlip,
        String slipFileName,
        String notes,
        String verificationNote,
        String paidByName,
        String verifiedByName,
        String receiptNumber,
        Instant submittedAt,
        Instant verifiedAt
) {
}
