package com.barilog.dtos.response;

import com.barilog.entities.RideStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Data
public class CarpoolRideResponse {
    private Long id;
    private Long buildingId;
    private String pickup;
    private String destination;
    private LocalDate rideDate;
    private String departureTime;
    private Integer totalSeats;
    private int seatsLeft;
    private BigDecimal fare;
    private String carNumber;
    private String driverPhone;
    private Long driverId;
    private String driverName;
    private String driverUnit;
    private RideStatus status;
    private String moderationNote;
    /** Set once the driver has started the ride */
    private Instant startedAt;
    /** Set once the driver has reached the destination (waiting for manager confirmation) */
    private Instant endedAt;
    /** True when the driver can start the ride now */
    private boolean startable;
    private boolean ownedByMe;
    private boolean bookedByMe;
    /** True while the ride can still be booked (open, seats left, not departed) */
    private boolean bookable;
    /** Passengers: only for the driver and managers */
    private List<RideBookingInfo> passengers;
    private Instant createdAt;
}
