package com.barilog.dtos.request;

import java.time.LocalDate;

public record QuotationAwardRequest(
        LocalDate awardedDate,
        String awardNotes
) {}
