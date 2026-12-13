package com.barilog.dtos.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A ride offer for any future date and time chosen by the driver. */
@Data
public class CarpoolRideRequest {

    @NotNull(message = "Building is required")
    private Long buildingId;

    @NotBlank(message = "Pickup location is required")
    @Size(max = 150, message = "Pickup must be at most 150 characters")
    private String pickup;

    @NotBlank(message = "Destination is required")
    @Size(max = 150, message = "Destination must be at most 150 characters")
    private String destination;

    @NotNull(message = "Ride date is required")
    private LocalDate rideDate;

    @NotBlank(message = "Departure time is required")
    @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Departure time must be in HH:mm format")
    private String departureTime;

    @NotNull(message = "Number of seats is required")
    @Min(value = 1, message = "Offer at least 1 seat")
    @Max(value = 6, message = "At most 6 seats")
    private Integer totalSeats;

    @NotNull(message = "Fare is required (enter 0 if free)")
    @DecimalMin(value = "0.0", message = "Fare cannot be negative")
    @Digits(integer = 6, fraction = 2, message = "Fare is too large")
    private BigDecimal fare;

    @NotBlank(message = "Car number is required")
    @Size(max = 30, message = "Car number must be at most 30 characters")
    private String carNumber;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^(?:\\+?88)?01[3-9]\\d{8}$", message = "Enter a valid Bangladeshi mobile number, e.g. 01712345678")
    private String driverPhone;
}
