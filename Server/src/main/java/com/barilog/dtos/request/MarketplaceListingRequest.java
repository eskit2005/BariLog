package com.barilog.dtos.request;

import com.barilog.entities.ListingCategory;
import com.barilog.entities.TutorUniversity;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * TUTORING:       classLevel, preferredUniversities (at least one) and price (monthly salary) are required;
 *                 title is optional (generated from the class level); description holds subjects/schedule.
 * USED_FURNITURE: title (item name), description and price are required.
 */
@Data
public class MarketplaceListingRequest {

    @NotNull(message = "Building is required")
    private Long buildingId;

    @NotNull(message = "Category is required")
    private ListingCategory category;

    @Size(max = 150, message = "Title must be at most 150 characters")
    private String title;

    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    @NotNull(message = "Please enter an amount")
    @DecimalMin(value = "0.0", message = "Amount cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Amount is too large")
    private BigDecimal price;

    @Size(max = 40, message = "Class level is too long")
    private String classLevel;

    private List<TutorUniversity> preferredUniversities;
}
