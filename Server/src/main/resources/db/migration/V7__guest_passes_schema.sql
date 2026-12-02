-- =============================================================================
-- Migration V7: Guest Ashbe - Visitor Pre-Approval and Gate Entry (SQLite)
-- Residents request guest passes, managers approve or deny, approval issues a
-- 3-digit gate code that only the requesting resident sees. Security enters the
-- code the guest gives at the gate to verify and check the guest in.
-- =============================================================================

CREATE TABLE IF NOT EXISTS guest_passes (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    apartment_id BIGINT NOT NULL,
    unit_number_snapshot VARCHAR(30) NOT NULL,
    resident_id BIGINT NOT NULL,
    guest_name VARCHAR(150) NOT NULL,
    number_of_guests INTEGER NOT NULL DEFAULT 1,
    visit_date DATE NOT NULL,
    expected_time VARCHAR(20),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    access_code VARCHAR(3),
    decision_note VARCHAR(255),
    decided_by_user_id BIGINT,
    decided_at TIMESTAMP,
    checked_in_by_user_id BIGINT,
    checked_in_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_guest_pass_status CHECK (status IN ('PENDING', 'APPROVED', 'DENIED', 'CANCELLED', 'CHECKED_IN')),
    CONSTRAINT chk_guest_pass_count CHECK (number_of_guests BETWEEN 1 AND 20),
    CONSTRAINT fk_guest_pass_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_guest_pass_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE CASCADE,
    CONSTRAINT fk_guest_pass_resident FOREIGN KEY (resident_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_guest_pass_decider FOREIGN KEY (decided_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_guest_pass_checker FOREIGN KEY (checked_in_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_guest_passes_building_date ON guest_passes(building_id, visit_date);
CREATE INDEX IF NOT EXISTS idx_guest_passes_resident ON guest_passes(resident_id);
