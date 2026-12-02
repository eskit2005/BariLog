package com.barilog.dtos.request;

import com.barilog.entities.EmergencyContact;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ResidentProfileRequest {

    private Long buildingId;

    private Long residentId;

    @NotBlank(message = "Name is required")
    @Size(min = 2, max = 150, message = "Name must be between 2 and 150 characters")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Please provide a valid email address")
    @Size(max = 150, message = "Email cannot exceed 150 characters")
    private String email;

    @NotBlank(message = "Phone number is required")
    @Size(min = 6, max = 30, message = "Phone number must be between 6 and 30 characters")
    @Pattern(regexp = "^[+0-9\\s\\-\\(\\)]{6,30}$", message = "Please provide a valid phone number")
    private String phoneNumber;

    @NotBlank(message = "Resident classification is required (OWNER or TENANT)")
    private String classification;

    @Size(max = 50, message = "NID/Passport number cannot exceed 50 characters")
    private String nidPassportNumber;

    @Size(max = 100, message = "Occupation cannot exceed 100 characters")
    private String occupation;

    private LocalDate dateOfBirth;

    @Size(max = 255, message = "Permanent address cannot exceed 255 characters")
    private String permanentAddress;

    @Valid
    private EmergencyContact emergencyContact;
}
