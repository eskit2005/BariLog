package com.barilog.dtos.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class TenancyAgreementRequest {

    @NotNull(message = "Apartment ID is required")
    private Long apartmentId;

    @NotNull(message = "Resident profile ID is required")
    private Long residentProfileId;

    private String residentClassification;

    @NotNull(message = "Commencement date is required")
    private LocalDate commencementDate;

    private LocalDate expiryDate;

    @DecimalMin(value = "0.0", message = "Monthly rent must be zero or greater")
    private BigDecimal monthlyRent;

    @DecimalMin(value = "0.0", message = "Security deposit must be zero or greater")
    private BigDecimal securityDeposit;

    private String rentalTerms;

    private LocalDate moveInInspectionDate;

    private String moveInInspectionNotes;
}
