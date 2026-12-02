package com.barilog.dtos.response;

import com.barilog.entities.GuestPassStatus;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
public class GuestPassResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private Long apartmentId;
    private String unitNumber;
    private Integer floorNumber;
    private Long residentId;
    private String residentName;
    private String residentPhone;
    private String guestName;
    private Integer numberOfGuests;
    private LocalDate visitDate;
    private String expectedTime;
    private GuestPassStatus status;
    private boolean expired;
    /** Only filled for the resident who requested the pass. Never sent to managers or security. */
    private String accessCode;
    private String decisionNote;
    private String decidedByName;
    private Instant decidedAt;
    private String checkedInByName;
    private Instant checkedInAt;
    private Instant createdAt;
}
