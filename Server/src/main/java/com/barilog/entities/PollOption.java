package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** One selectable option of a building poll (Feature 16). */
@Getter
@Setter
@Entity
@Table(name = "poll_options")
public class PollOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @Column(name = "label", nullable = false, length = 200)
    private String label;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;
}
