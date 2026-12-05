package com.barilog.dtos.request;

public record VerifyPaymentRequest(
        Boolean approved,
        String verificationNote
) {
}
