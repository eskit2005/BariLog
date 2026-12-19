package com.barilog.dtos.response;

/** A flat with a current resident: the options security can pick from when logging a parcel. */
public record ParcelUnitResponse(
        Long buildingId,
        String buildingName,
        Long apartmentId,
        String unitNumber,
        Integer floorNumber,
        Long residentId,
        String residentName
) {
}
