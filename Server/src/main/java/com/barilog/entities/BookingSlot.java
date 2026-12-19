package com.barilog.entities;

/** Fixed daily booking slots for shared facilities (Feature 13). */
public enum BookingSlot {
    MORNING("Morning", "08:00", "12:00"),
    AFTERNOON("Afternoon", "12:00", "16:00"),
    EVENING("Evening", "16:00", "20:00"),
    FULL_DAY("Full Day", "08:00", "20:00");

    private final String label;
    private final String startTime;
    private final String endTime;

    BookingSlot(String label, String startTime, String endTime) {
        this.label = label;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public String getLabel() {
        return label;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    /** True when this slot and the other slot cannot both be booked on the same day. */
    public boolean overlaps(BookingSlot other) {
        return this == other || this == FULL_DAY || other == FULL_DAY;
    }
}
