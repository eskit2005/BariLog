package com.barilog.mappers;

import com.barilog.dtos.response.CarpoolRideResponse;
import com.barilog.entities.CarpoolRide;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface CarpoolRideMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "driverId", source = "driver.id")
    @Mapping(target = "driverName", source = "driver.name")
    // Filled in by the service (depends on bookings and on who is viewing)
    @Mapping(target = "seatsLeft", ignore = true)
    @Mapping(target = "driverUnit", ignore = true)
    @Mapping(target = "ownedByMe", ignore = true)
    @Mapping(target = "bookedByMe", ignore = true)
    @Mapping(target = "bookable", ignore = true)
    @Mapping(target = "startable", ignore = true)
    @Mapping(target = "passengers", ignore = true)
    CarpoolRideResponse toResponse(CarpoolRide ride);
}
