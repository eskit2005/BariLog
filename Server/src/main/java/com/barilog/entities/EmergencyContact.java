package com.barilog.entities;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Domain model representing a resident's emergency contact mapped directly
 * to the existing emergency contact columns on {@link Resident}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmergencyContact {

    @Size(max = 150, message = "Emergency contact name cannot exceed 150 characters")
    private String name;

    @Size(max = 50, message = "Emergency contact relationship cannot exceed 50 characters")
    private String relationship;

    @Size(max = 30, message = "Emergency contact phone cannot exceed 30 characters")
    private String phone;
}
