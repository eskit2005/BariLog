package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Single inspection step inside an {@link InspectionChecklist}.
 */
@Getter
@Setter
@Entity
@Table(name = "inspection_checklist_items")
public class InspectionChecklistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checklist_id", nullable = false)
    private InspectionChecklist checklist;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "item_label", nullable = false, length = 255)
    private String itemLabel;

    @Column(name = "is_required", nullable = false)
    private Boolean isRequired = true;
}
