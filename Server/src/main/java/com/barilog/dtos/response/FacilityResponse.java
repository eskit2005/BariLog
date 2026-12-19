package com.barilog.dtos.response;

import com.barilog.entities.FacilityType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class FacilityResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private String name;
    private FacilityType facilityType;
    private String description;
    private Integer capacity;
    private BigDecimal cleaningFee;
    private Boolean requiresApproval;
    private Integer maxWeekendBookingsPerMonth;
    private Boolean active;
    private Instant createdAt;
    private Instant updatedAt;
}
