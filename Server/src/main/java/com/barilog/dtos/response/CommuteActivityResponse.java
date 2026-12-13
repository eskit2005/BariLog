package com.barilog.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Something that happened in CommuteMate, for the notification count.
 * type: NEW_RIDE, SEAT_BOOKED, BOOKING_CANCELLED, RIDE_CANCELLED (residents),
 *       RIDE_AWAITING_CONFIRMATION (managers)
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CommuteActivityResponse {
    private String type;
    private Long rideId;
    private String label;
    private Instant at;
}
