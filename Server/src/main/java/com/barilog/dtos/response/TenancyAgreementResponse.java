package com.barilog.dtos.response;

import com.barilog.entities.TenancyStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Data
public class TenancyAgreementResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private Long apartmentId;
    private String unitNumber;
    private Integer floorNumber;
    private String blockWing;
    private Long residentProfileId;
    private Long residentId;
    private String residentName;
    private String residentEmail;
    private String residentPhone;
    private String residentClassification;
    private TenancyStatus status;
    private LocalDate commencementDate;
    private LocalDate expiryDate;
    private BigDecimal monthlyRent;
    private BigDecimal securityDeposit;
    private String rentalTerms;
    private LocalDate moveInInspectionDate;
    private String moveInInspectionStatus;
    private String moveInInspectionNotes;
    private LocalDate moveOutInspectionDate;
    private String moveOutInspectionStatus;
    private String moveOutInspectionNotes;
    private LocalDate terminationDate;
    private String terminationReason;
    private Instant archivedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
