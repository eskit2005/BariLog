package com.barilog.dtos.request;

import com.barilog.entities.BookingSlot;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class FacilityBookingRequest {

    @NotNull(message = "Choose a facility")
    private Long facilityId;

    @NotNull(message = "Choose a booking date")
    private LocalDate bookingDate;

    @NotNull(message = "Choose a slot")
    private BookingSlot slot;

    @Min(value = 1, message = "Guest count must be at least 1")
    @Max(value = 1000, message = "Guest count must be at most 1000")
    private Integer guestCount = 1;

    @NotBlank(message = "Tell the manager what the booking is for")
    @Size(max = 500, message = "Purpose must be at most 500 characters")
    private String purpose;
}
