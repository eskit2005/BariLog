package com.barilog.mappers;

import com.barilog.dtos.response.MarketplaceListingResponse;
import com.barilog.entities.MarketplaceListing;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface MarketplaceMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "ownerId", source = "owner.id")
    @Mapping(target = "ownerName", source = "owner.name")
    // Filled in by the service, which knows the viewer, the flats and who may see booking details
    @Mapping(target = "preferredUniversities", ignore = true)
    @Mapping(target = "ownerUnit", ignore = true)
    @Mapping(target = "ownedByMe", ignore = true)
    @Mapping(target = "respondedByMe", ignore = true)
    @Mapping(target = "responseCount", ignore = true)
    @Mapping(target = "bookedByMe", ignore = true)
    @Mapping(target = "bookedByName", ignore = true)
    @Mapping(target = "bookedByUnit", ignore = true)
    @Mapping(target = "bookedAt", ignore = true)
    @Mapping(target = "myApplicationStatus", ignore = true)
    @Mapping(target = "selectedTutorName", ignore = true)
    @Mapping(target = "selectedTutorUnit", ignore = true)
    @Mapping(target = "selectedTutorUniversity", ignore = true)
    MarketplaceListingResponse toResponse(MarketplaceListing listing);
}
