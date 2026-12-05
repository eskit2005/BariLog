package com.barilog.dtos.response;

import com.barilog.entities.ChargePayer;
import com.barilog.entities.ServiceChargeStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ServiceChargeResponse(
        Long id,
        String invoiceNumber,
        Long apartmentId,
        String unitNumber,
        Long buildingId,
        LocalDate billingMonth,
        BigDecimal totalAmount,
        ServiceChargeStatus status,
        ChargePayer payerType,
        Instant generatedAt,
        List<ServiceChargeItemResponse> items,
        List<BillPaymentResponse> payments
) {
}
