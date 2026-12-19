package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Shared Facility Booking (Feature 13): a building resource such as a community
 * hall, rooftop garden, BBQ patio or guest parking slot that residents can book.
 */
@Getter
@Setter
@Entity
@Table(name = "shared_facilities")
public class SharedFacility {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "facility_type", nullable = false, length = 30)
    private FacilityType facilityType;

    @Column(name = "description", length = 500)
    private String description;

    /** Maximum number of guests allowed per booking. */
    @Column(name = "capacity", nullable = false)
    private Integer capacity = 1;

    @Column(name = "cleaning_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal cleaningFee = BigDecimal.ZERO;

    @Column(name = "requires_approval", nullable = false)
    private Boolean requiresApproval = true;

    /** Maximum weekend bookings per resident, per building, per calendar month. */
    @Column(name = "max_weekend_bookings_per_month", nullable = false)
    private Integer maxWeekendBookingsPerMonth = 1;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
