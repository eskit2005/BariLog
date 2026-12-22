package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/** One resident's read receipt for a notice (Feature 16). */
@Getter
@Setter
@Entity
@Table(name = "notice_receipts",
        uniqueConstraints = @UniqueConstraint(name = "uq_notice_receipt", columnNames = {"notice_id", "user_id"}))
public class NoticeReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "notice_id", nullable = false)
    private Notice notice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @CreationTimestamp
    @Column(name = "read_at", updatable = false)
    private Instant readAt;
}
