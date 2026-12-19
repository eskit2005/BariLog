package com.barilog.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Persisted inspection checklist result tied to a generated {@link PreventiveWorkOrder}.
 */
@Getter
@Setter
@Entity
@Table(name = "work_order_checklist_results")
public class WorkOrderChecklistResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "work_order_id", nullable = false)
    private PreventiveWorkOrder workOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checklist_item_id")
    private InspectionChecklistItem checklistItem;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(name = "item_label_snapshot", nullable = false, length = 255)
    private String itemLabelSnapshot;

    @Column(name = "is_required", nullable = false)
    private Boolean isRequired = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", nullable = false, length = 20)
    private ChecklistItemResultStatus resultStatus = ChecklistItemResultStatus.PENDING;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
