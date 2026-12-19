package com.barilog.dtos.response;

import java.math.BigDecimal;
import java.time.Instant;

public record VendorProfileResponse(
        Long id,
        Long buildingId,
        String buildingName,
        String name,
        String companyName,
        String tradeSpecialty,
        String contactPerson,
        String phoneNumber,
        String email,
        String address,
        BigDecimal rating,
        Boolean isApproved,
        String notes,
        String createdByName,
        String updatedByName,
        Instant createdAt,
        Instant updatedAt
) {}
