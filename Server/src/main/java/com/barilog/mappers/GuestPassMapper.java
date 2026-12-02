package com.barilog.mappers;

import com.barilog.dtos.response.GuestPassResponse;
import com.barilog.entities.GuestPass;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface GuestPassMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "buildingName", source = "building.name")
    @Mapping(target = "apartmentId", source = "apartment.id")
    @Mapping(target = "unitNumber", source = "unitNumberSnapshot")
    @Mapping(target = "floorNumber", source = "apartment.floor.floorNumber")
    @Mapping(target = "residentId", source = "resident.id")
    @Mapping(target = "residentName", source = "resident.name")
    @Mapping(target = "residentPhone", source = "resident.phoneNumber")
    @Mapping(target = "decidedByName", source = "decidedBy.name")
    @Mapping(target = "checkedInByName", source = "checkedInBy.name")
    // The service decides whether the viewer may see the code and whether the pass has expired
    @Mapping(target = "accessCode", ignore = true)
    @Mapping(target = "expired", ignore = true)
    GuestPassResponse toResponse(GuestPass pass);
}
