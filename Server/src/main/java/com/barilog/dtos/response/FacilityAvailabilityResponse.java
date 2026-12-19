package com.barilog.dtos.response;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class FacilityAvailabilityResponse {
    private Long facilityId;
    private String facilityName;
    private LocalDate from;
    private LocalDate to;
    private List<DayAvailabilityResponse> days;
}
