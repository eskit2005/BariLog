package com.barilog.mappers;

import com.barilog.dtos.response.ParcelResponse;
import com.barilog.entities.Parcel;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ParcelMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "buildingName", source = "building.name")
    @Mapping(target = "apartmentId", source = "apartment.id")
    @Mapping(target = "unitNumber", source = "unitNumberSnapshot")
    @Mapping(target = "floorNumber", source = "apartment.floor.floorNumber")
    @Mapping(target = "residentId", source = "resident.id")
    @Mapping(target = "residentName", source = "resident.name")
    @Mapping(target = "loggedByName", source = "loggedBy.name")
    @Mapping(target = "collectedByName", source = "collectedBy.name")
    // The service decides whether the viewer may see the pickup code
    @Mapping(target = "pickupCode", ignore = true)
    ParcelResponse toResponse(Parcel parcel);
}
