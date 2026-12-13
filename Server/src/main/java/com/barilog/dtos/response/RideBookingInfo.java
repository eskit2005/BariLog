package com.barilog.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A passenger on a ride, as seen by the driver and managers. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RideBookingInfo {
    private Long id;
    private String riderName;
    private String riderUnit;
    private String phone;
    private Instant bookedAt;
}
