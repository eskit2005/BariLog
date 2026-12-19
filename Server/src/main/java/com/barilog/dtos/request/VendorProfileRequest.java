package com.barilog.dtos.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record VendorProfileRequest(
        @NotNull(message = "buildingId is required") Long buildingId,
        @NotBlank(message = "Vendor name is required")
        @Size(max = 150, message = "Vendor name must be 150 characters or fewer")
        String name,
        @Size(max = 150, message = "Company name must be 150 characters or fewer")
        String companyName,
        @NotBlank(message = "Trade specialty is required")
        @Size(max = 100, message = "Trade specialty must be 100 characters or fewer")
        String tradeSpecialty,
        @Size(max = 150, message = "Contact person must be 150 characters or fewer")
        String contactPerson,
        @NotBlank(message = "Phone number is required")
        @Size(max = 40, message = "Phone number must be 40 characters or fewer")
        String phoneNumber,
        @Email(message = "Email must be valid")
        @Size(max = 150, message = "Email must be 150 characters or fewer")
        String email,
        @Size(max = 255, message = "Address must be 255 characters or fewer")
        String address,
        @DecimalMin(value = "1.0", message = "Rating must be between 1.0 and 5.0")
        @DecimalMax(value = "5.0", message = "Rating must be between 1.0 and 5.0")
        BigDecimal rating,
        Boolean isApproved,
        String notes
) {}
