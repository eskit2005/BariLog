package com.barilog.dtos.request;

import com.barilog.entities.FacilityType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Create or update a shared facility (Feature 13). Building ID is required on create. */
@Data
public class FacilityRequest {

    private Long buildingId;

    @NotBlank(message = "Facility name is required")
    @Size(max = 120, message = "Facility name must be at most 120 characters")
    private String name;

    @NotNull(message = "Choose a facility type")
    private FacilityType facilityType;

    @Size(max = 500, message = "Description must be at most 500 characters")
    private String description;

    @NotNull(message = "Capacity is required")
    @Min(value = 1, message = "Capacity must be at least 1")
    @Max(value = 1000, message = "Capacity must be at most 1000")
    private Integer capacity;

    @DecimalMin(value = "0.0", message = "Cleaning fee cannot be negative")
    private BigDecimal cleaningFee;

    private Boolean requiresApproval;

    @Min(value = 0, message = "Weekend booking limit cannot be negative")
    @Max(value = 31, message = "Weekend booking limit is too large")
    private Integer maxWeekendBookingsPerMonth;

    private Boolean active;
}
