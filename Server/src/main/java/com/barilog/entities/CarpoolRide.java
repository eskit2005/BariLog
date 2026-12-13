package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** CommuteMate: a one-way ride a resident offers on a chosen date and time. */
@Getter
@Setter
@Entity
@Table(name = "carpool_rides")
public class CarpoolRide {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_id", nullable = false)
    private User driver;

    @Column(name = "pickup", nullable = false, length = 150)
    private String pickup;

    @Column(name = "destination", nullable = false, length = 150)
    private String destination;

    @Column(name = "ride_date", nullable = false)
    private LocalDate rideDate;

    /** 24-hour "HH:mm" */
    @Column(name = "departure_time", nullable = false, length = 5)
    private String departureTime;

    @Column(name = "total_seats", nullable = false)
    private Integer totalSeats;

    @Column(name = "fare", nullable = false, precision = 10, scale = 2)
    private BigDecimal fare;

    @Column(name = "car_number", nullable = false, length = 30)
    private String carNumber;

    @Column(name = "driver_phone", nullable = false, length = 20)
    private String driverPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RideStatus status = RideStatus.OPEN;

    /** Set when the driver starts the ride */
    @Column(name = "started_at")
    private Instant startedAt;

    /** Set when the driver reaches the destination; waits for a manager to confirm */
    @Column(name = "ended_at")
    private Instant endedAt;

    /** Set when a manager confirms the trip (Done); the ride then disappears everywhere */
    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "moderation_note", length = 255)
    private String moderationNote;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
