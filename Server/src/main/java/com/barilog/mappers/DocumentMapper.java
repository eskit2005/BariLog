package com.barilog.mappers;

import com.barilog.dtos.response.DocumentResponse;
import com.barilog.entities.DocumentMetadata;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Mapper(componentModel = "spring")
public interface DocumentMapper {

    @Mapping(target = "buildingId", source = "building.id")
    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "uploadedByName", source = "uploadedBy.name")
    @Mapping(target = "daysUntilExpiry", ignore = true)
    @Mapping(target = "expired", ignore = true)
    DocumentResponse toResponse(DocumentMetadata document);

    @AfterMapping
    default void computeExpiry(DocumentMetadata document, @MappingTarget DocumentResponse response) {
        response.setArchived(Boolean.TRUE.equals(document.getArchived()));
        if (document.getExpiryDate() != null) {
            long days = ChronoUnit.DAYS.between(LocalDate.now(), document.getExpiryDate());
            response.setDaysUntilExpiry(days);
            response.setExpired(days < 0);
        }
    }
}
