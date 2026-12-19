package com.barilog.entities;

import java.time.LocalDate;

public enum RecurrencePattern {
    WEEKLY,
    MONTHLY,
    QUARTERLY,
    ANNUALLY;

    /**
     * Calculates the next scheduled date after {@code from} according to this recurrence interval.
     */
    public LocalDate nextDate(LocalDate from) {
        return switch (this) {
            case WEEKLY -> from.plusWeeks(1);
            case MONTHLY -> from.plusMonths(1);
            case QUARTERLY -> from.plusMonths(3);
            case ANNUALLY -> from.plusYears(1);
        };
    }
}
