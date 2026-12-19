package com.barilog.dtos.response;

import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class DayAvailabilityResponse {
    private LocalDate date;
    private String dayOfWeek;
    private boolean weekend;
    private List<SlotAvailabilityResponse> slots;
}
