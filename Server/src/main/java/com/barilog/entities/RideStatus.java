package com.barilog.entities;

public enum RideStatus {
    /** Seats available */
    OPEN,
    /** Every seat booked */
    FULL,
    /** Cancelled by the driver */
    CLOSED,
    /** Hidden by a building manager */
    HIDDEN
}
