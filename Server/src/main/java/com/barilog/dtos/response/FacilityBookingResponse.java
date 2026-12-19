package com.barilog.dtos.response;

import com.barilog.entities.BookingSlot;
import com.barilog.entities.FacilityBookingStatus;
import com.barilog.entities.FacilityType;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Data
public class FacilityBookingResponse {
    private Long id;
    private Long facilityId;
    private String facilityName;
    private FacilityType facilityType;
    private Long buildingId;
    private String buildingName;
    private Long bookedById;
    private String bookedByName;
    private LocalDate bookingDate;
    private BookingSlot slot;
    private String startTime;
    private String endTime;
    private FacilityBookingStatus status;
    private Integer guestCount;
    private String purpose;
    private BigDecimal cleaningFee;
    private String decisionNote;
    private String decidedByName;
    private Instant decidedAt;
    private Instant cancelledAt;
    private Instant createdAt;
    private Instant updatedAt;
    private Boolean weekend;
}
