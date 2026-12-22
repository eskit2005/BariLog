package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** One resident's confirmation that they read a decision resolution (Feature 16). */
@Getter
@Setter
@Entity
@Table(name = "decision_receipts",
        uniqueConstraints = @UniqueConstraint(name = "uq_decision_receipt", columnNames = {"decision_id", "user_id"}))
public class DecisionReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decision_id", nullable = false)
    private CommunityDecision decision;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @CreationTimestamp
    @Column(name = "read_at", updatable = false)
    private Instant readAt;
}
