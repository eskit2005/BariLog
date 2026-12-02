package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "tenancy_agreements")
public class TenancyAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "apartment_id")
    private Apartment apartment;

    @Column(name = "unit_number_snapshot", nullable = false, length = 30)
    private String unitNumberSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resident_profile_id", nullable = false)
    private ResidentProfile residentProfile;

    @Column(name = "resident_classification", nullable = false, length = 20)
    private String residentClassification; // "OWNER" or "TENANT"

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TenancyStatus status = TenancyStatus.ACTIVE;

    @Column(name = "commencement_date", nullable = false)
    private LocalDate commencementDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "monthly_rent", precision = 12, scale = 2)
    private BigDecimal monthlyRent;

    @Column(name = "security_deposit", precision = 12, scale = 2)
    private BigDecimal securityDeposit;

    @Column(name = "rental_terms", columnDefinition = "TEXT")
    private String rentalTerms;

    @Column(name = "move_in_inspection_date")
    private LocalDate moveInInspectionDate;

    @Column(name = "move_in_inspection_status", nullable = false, length = 20)
    private String moveInInspectionStatus = "PENDING";

    @Column(name = "move_in_inspection_notes", columnDefinition = "TEXT")
    private String moveInInspectionNotes;

    @Column(name = "move_out_inspection_date")
    private LocalDate moveOutInspectionDate;

    @Column(name = "move_out_inspection_status", nullable = false, length = 20)
    private String moveOutInspectionStatus = "PENDING";

    @Column(name = "move_out_inspection_notes", columnDefinition = "TEXT")
    private String moveOutInspectionNotes;

    @Column(name = "termination_date")
    private LocalDate terminationDate;

    @Column(name = "termination_reason", columnDefinition = "TEXT")
    private String terminationReason;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", insertable = false)
    private Instant updatedAt;
}
