package com.barilog.dtos.request;

import com.barilog.entities.PaymentMethod;

public record OnlinePaymentRequest(
        PaymentMethod paymentMethod,
        String gatewayChannel,
        String notes
) {
}
