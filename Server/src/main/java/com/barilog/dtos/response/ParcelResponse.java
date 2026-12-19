package com.barilog.dtos.response;

import com.barilog.entities.ParcelStatus;
import lombok.Data;

import java.time.Instant;

@Data
public class ParcelResponse {
    private Long id;
    private Long buildingId;
    private String buildingName;
    private Long apartmentId;
    private String unitNumber;
    private Integer floorNumber;
    private Long residentId;
    private String residentName;
    private String courierName;
    private String description;
    private ParcelStatus status;
    /** Only filled for the resident who owns the parcel while it is waiting at the desk. */
    private String pickupCode;
    private String loggedByName;
    private Instant receivedAt;
    private String collectedByName;
    private Instant collectedAt;
    private Instant createdAt;
}
