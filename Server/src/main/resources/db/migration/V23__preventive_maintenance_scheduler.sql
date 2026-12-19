-- =============================================================================
-- Migration V23: Feature 11 (R11) - Preventive Maintenance Scheduler (SQLite)
-- =============================================================================

-- 1. Recurring preventive maintenance schedules per building
CREATE TABLE IF NOT EXISTS preventive_schedules (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    equipment_name VARCHAR(150) NOT NULL,
    description TEXT,
    recurrence_pattern VARCHAR(20) NOT NULL,
    start_date DATE NOT NULL,
    next_due_date DATE NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT 1,
    assigned_staff_id BIGINT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_preventive_recurrence CHECK (
        recurrence_pattern IN ('WEEKLY', 'MONTHLY', 'QUARTERLY', 'ANNUALLY')
    ),
    CONSTRAINT fk_prev_sched_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_prev_sched_staff FOREIGN KEY (assigned_staff_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_prev_sched_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_prev_sched_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_prev_sched_building
    ON preventive_schedules(building_id);
CREATE INDEX IF NOT EXISTS idx_prev_sched_due
    ON preventive_schedules(is_active, next_due_date);

-- 2. Inspection checklist attached to a preventive schedule
CREATE TABLE IF NOT EXISTS inspection_checklists (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    schedule_id BIGINT NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_checklist_schedule FOREIGN KEY (schedule_id) REFERENCES preventive_schedules(id) ON DELETE CASCADE
);

-- 3. Template checklist items for an inspection checklist
CREATE TABLE IF NOT EXISTS inspection_checklist_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    checklist_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    item_label VARCHAR(255) NOT NULL,
    is_required BOOLEAN NOT NULL DEFAULT 1,
    CONSTRAINT fk_checklist_item_list FOREIGN KEY (checklist_id) REFERENCES inspection_checklists(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_checklist_items_list
    ON inspection_checklist_items(checklist_id, sort_order);

-- 4. Generated preventive maintenance work orders (one per schedule + scheduled_date)
CREATE TABLE IF NOT EXISTS preventive_work_orders (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    schedule_id BIGINT NOT NULL,
    building_id BIGINT NOT NULL,
    title_snapshot VARCHAR(150) NOT NULL,
    equipment_snapshot VARCHAR(150) NOT NULL,
    instructions_snapshot TEXT,
    scheduled_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    assigned_staff_id BIGINT,
    completed_by_user_id BIGINT,
    completed_at TIMESTAMP,
    completion_notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_work_order_schedule_date UNIQUE (schedule_id, scheduled_date),
    CONSTRAINT chk_work_order_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'COMPLETED')),
    CONSTRAINT fk_wo_schedule FOREIGN KEY (schedule_id) REFERENCES preventive_schedules(id) ON DELETE RESTRICT,
    CONSTRAINT fk_wo_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE RESTRICT,
    CONSTRAINT fk_wo_staff FOREIGN KEY (assigned_staff_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_wo_completed_by FOREIGN KEY (completed_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_work_orders_building_date
    ON preventive_work_orders(building_id, scheduled_date);
CREATE INDEX IF NOT EXISTS idx_work_orders_staff_status
    ON preventive_work_orders(assigned_staff_id, status);

-- 5. Recorded checklist inspection results stored against each generated work order
CREATE TABLE IF NOT EXISTS work_order_checklist_results (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    work_order_id BIGINT NOT NULL,
    checklist_item_id BIGINT,
    sort_order INT NOT NULL DEFAULT 0,
    item_label_snapshot VARCHAR(255) NOT NULL,
    is_required BOOLEAN NOT NULL DEFAULT 1,
    result_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    notes VARCHAR(500),
    updated_at TIMESTAMP,
    CONSTRAINT chk_wo_result_status CHECK (result_status IN ('PENDING', 'PASS', 'FAIL', 'NA')),
    CONSTRAINT fk_wo_result_order FOREIGN KEY (work_order_id) REFERENCES preventive_work_orders(id) ON DELETE CASCADE,
    CONSTRAINT fk_wo_result_item FOREIGN KEY (checklist_item_id) REFERENCES inspection_checklist_items(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_wo_results_order
    ON work_order_checklist_results(work_order_id, sort_order);
