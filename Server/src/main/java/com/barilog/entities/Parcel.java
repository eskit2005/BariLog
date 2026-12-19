package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * Parcel Register: a parcel, letter or food delivery left at the security desk
 * for a flat. Security logs it, the resident collects it with a 4-digit pickup code.
 */
@Getter
@Setter
@Entity
@Table(name = "parcels")
public class Parcel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id", nullable = false)
    private Apartment apartment;

    /** Unit number at the time the parcel was logged. */
    @Column(name = "unit_number_snapshot", nullable = false, length = 30)
    private String unitNumberSnapshot;

    /** The resident who is expected to collect the parcel. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resident_id", nullable = false)
    private User resident;

    @Column(name = "courier_name", nullable = false, length = 120)
    private String courierName;

    @Column(name = "description", length = 255)
    private String description;

    /** 4-digit code the resident tells security at collection. Only the resident sees it. */
    @Column(name = "pickup_code", length = 4)
    private String pickupCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ParcelStatus status = ParcelStatus.RECEIVED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "logged_by_user_id")
    private User loggedBy;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "collected_by_user_id")
    private User collectedBy;

    @Column(name = "collected_at")
    private Instant collectedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;
}
