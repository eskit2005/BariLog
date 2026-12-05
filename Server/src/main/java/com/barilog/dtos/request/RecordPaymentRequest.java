package com.barilog.dtos.request;

import com.barilog.entities.PaymentMethod;

public record RecordPaymentRequest(
        PaymentMethod paymentMethod,
        String transactionReference,
        String notes
) {
}
