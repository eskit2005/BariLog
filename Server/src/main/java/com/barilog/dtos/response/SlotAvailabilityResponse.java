package com.barilog.dtos.response;

import com.barilog.entities.BookingSlot;
import com.barilog.entities.FacilityBookingStatus;
import lombok.Data;

@Data
public class SlotAvailabilityResponse {
    private BookingSlot slot;
    private String label;
    private String startTime;
    private String endTime;
    private boolean available;
    private Long bookingId;
    private FacilityBookingStatus bookingStatus;
    private boolean mine;
}
