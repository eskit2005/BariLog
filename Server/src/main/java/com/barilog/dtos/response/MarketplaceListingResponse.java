package com.barilog.dtos.response;

import com.barilog.entities.ApplicationStatus;
import com.barilog.entities.ListingCategory;
import com.barilog.entities.ListingStatus;
import com.barilog.entities.TutorUniversity;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
public class MarketplaceListingResponse {
    private Long id;
    private Long buildingId;
    private ListingCategory category;
    private String title;
    private String description;
    /** Monthly salary (tutoring) or asking price (furniture), BDT */
    private BigDecimal price;
    private String classLevel;
    private List<TutorUniversity> preferredUniversities;
    private ListingStatus status;
    private String moderationNote;
    private Long ownerId;
    private String ownerName;
    private String ownerUnit;
    private boolean ownedByMe;
    /** Tutoring: whether I already applied; count of applications (owner/manager) */
    private boolean respondedByMe;
    private long responseCount;
    /** Tutoring: the outcome of my own application (applicants only) */
    private ApplicationStatus myApplicationStatus;
    /** Tutoring: the chosen tutor, shown to the poster, managers and the chosen tutor */
    private String selectedTutorName;
    private String selectedTutorUnit;
    private TutorUniversity selectedTutorUniversity;
    /** Furniture booking: name/flat shown only to the seller, the booker and managers */
    private boolean bookedByMe;
    private String bookedByName;
    private String bookedByUnit;
    private Instant bookedAt;
    private Instant createdAt;
}
