package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Per-user notification channel & category preferences (Feature 18).
 */
@Getter
@Setter
@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "unpaid_bills", nullable = false)
    private Boolean unpaidBills = true;

    @Column(name = "upcoming_maintenance", nullable = false)
    private Boolean upcomingMaintenance = true;

    @Column(name = "booking_confirmations", nullable = false)
    private Boolean bookingConfirmations = true;

    @Column(name = "visitor_arrivals", nullable = false)
    private Boolean visitorArrivals = true;

    @Column(name = "unresolved_complaints", nullable = false)
    private Boolean unresolvedComplaints = true;

    @Column(name = "email_digest", nullable = false)
    private Boolean emailDigest = false;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;
}
