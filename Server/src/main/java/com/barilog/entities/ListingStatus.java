package com.barilog.entities;

public enum ListingStatus {
    /** Open: tutors can apply / furniture can be booked */
    ACTIVE,
    /** Furniture reserved by a resident, waiting for the seller to complete the sale */
    BOOKED,
    /** Closed by its owner (tutor found or furniture sold) */
    CLOSED,
    /** Hidden by a building manager */
    HIDDEN
}
