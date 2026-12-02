package com.barilog.dtos.response;

import com.barilog.entities.EmergencyContact;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
public class ResidentProfileResponse {
    private Long id;
    private Long residentId;
    private Long buildingId;
    private String buildingName;
    private String name;
    private String email;
    private String phoneNumber;
    private String classification;
    private String residentType;
    private String nidPassportNumber;
    private String occupation;
    private LocalDate dateOfBirth;
    private String permanentAddress;
    private EmergencyContact emergencyContact;
    private Long activeTenancyId;
    private String activeUnitNumber;
    private Boolean isActive;
    private Instant createdAt;
    private Instant updatedAt;
}
