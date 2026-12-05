package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "charge_rules")
public class ChargeRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 30)
    private ChargeRuleType ruleType;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "apply_to_vacant", nullable = false)
    private Boolean applyToVacant = true;

    /**
     * When true, this rule is billed to the flat's occupant (the tenant when rented)
     * on the occupant bill. Turn it off to bill only the flat owner.
     */
    @Column(name = "apply_to_tenant", nullable = false)
    private Boolean applyToTenant = true;

    /**
     * When true, this rule is billed to the flat owner on a separate owner bill as
     * well. A rule flagged for both makes two bills; a rule flagged only for the
     * owner bills just the owner. Flats without a registered owner are skipped.
     */
    @Column(name = "apply_to_owner", nullable = false)
    private Boolean applyToOwner = false;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", insertable = false)
    private Instant updatedAt;
}
