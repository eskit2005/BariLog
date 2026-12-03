package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "building_reserve_funds")
public class BuildingReserveFund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false, unique = true)
    private Building building;

    @Column(name = "sinking_fund_balance", nullable = false, precision = 12, scale = 2)
    private BigDecimal sinkingFundBalance = BigDecimal.ZERO;

    @Column(name = "reserve_fund_balance", nullable = false, precision = 12, scale = 2)
    private BigDecimal reserveFundBalance = BigDecimal.ZERO;

    @Column(name = "monthly_sinking_contribution", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlySinkingContribution = BigDecimal.ZERO;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_id")
    private User updatedBy;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void touch() {
        updatedAt = Instant.now();
    }
}
