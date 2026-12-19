package com.barilog.mappers;

import com.barilog.dtos.response.IncidentResponse;
import com.barilog.entities.Incident;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface IncidentMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "buildingName", source = "building.name")
    @Mapping(target = "apartmentId", source = "apartment.id")
    @Mapping(target = "unitNumber", source = "unitNumberSnapshot")
    @Mapping(target = "reporterId", source = "reporter.id")
    @Mapping(target = "reporterName", source = "reporter.name")
    @Mapping(target = "reporterRole", source = "reporter.role")
    @Mapping(target = "resolvedById", source = "resolvedBy.id")
    @Mapping(target = "resolvedByName", source = "resolvedBy.name")
    IncidentResponse toResponse(Incident incident);
}
