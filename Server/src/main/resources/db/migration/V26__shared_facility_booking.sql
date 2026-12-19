-- =============================================================================
-- Migration V26: Feature 13 - Shared Facility Booking (SQLite)
-- Facilities belong to a building and are booked in fixed daily slots.
-- A partial unique index and triggers prevent double bookings for active
-- (pending or approved) bookings, including FULL_DAY overlap.
-- =============================================================================

CREATE TABLE IF NOT EXISTS shared_facilities (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    facility_type VARCHAR(30) NOT NULL,
    description VARCHAR(500),
    capacity INTEGER NOT NULL DEFAULT 1,
    cleaning_fee NUMERIC(10, 2) NOT NULL DEFAULT 0,
    requires_approval BOOLEAN NOT NULL DEFAULT 1,
    max_weekend_bookings_per_month INTEGER NOT NULL DEFAULT 1,
    active BOOLEAN NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_facility_type CHECK (facility_type IN ('ROOFTOP_GARDEN', 'COMMUNITY_HALL', 'BBQ_PATIO', 'GUEST_PARKING', 'OTHER')),
    CONSTRAINT chk_facility_capacity CHECK (capacity >= 1),
    CONSTRAINT chk_facility_fee CHECK (cleaning_fee >= 0),
    CONSTRAINT chk_facility_weekend_limit CHECK (max_weekend_bookings_per_month >= 0),
    CONSTRAINT fk_facility_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS facility_bookings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    facility_id BIGINT NOT NULL,
    booked_by_user_id BIGINT NOT NULL,
    booking_date DATE NOT NULL,
    slot VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING_APPROVAL',
    guest_count INTEGER NOT NULL DEFAULT 1,
    purpose VARCHAR(500) NOT NULL,
    cleaning_fee NUMERIC(10, 2) NOT NULL DEFAULT 0,
    decision_note VARCHAR(255),
    decided_by_user_id BIGINT,
    decided_at TIMESTAMP,
    cancelled_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_booking_slot CHECK (slot IN ('MORNING', 'AFTERNOON', 'EVENING', 'FULL_DAY')),
    CONSTRAINT chk_booking_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT chk_booking_guests CHECK (guest_count >= 1),
    CONSTRAINT fk_booking_facility FOREIGN KEY (facility_id) REFERENCES shared_facilities(id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_user FOREIGN KEY (booked_by_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_decided_by FOREIGN KEY (decided_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_shared_facilities_building ON shared_facilities(building_id);
CREATE INDEX IF NOT EXISTS idx_facility_bookings_facility_date ON facility_bookings(facility_id, booking_date);
CREATE INDEX IF NOT EXISTS idx_facility_bookings_user ON facility_bookings(booked_by_user_id);

-- Fast exact-slot guard for active bookings.
CREATE UNIQUE INDEX IF NOT EXISTS uq_facility_booking_active_slot
    ON facility_bookings(facility_id, booking_date, slot)
    WHERE status IN ('PENDING_APPROVAL', 'APPROVED');

-- Overlap guard: FULL_DAY conflicts with every other slot; other slots are disjoint.
CREATE TRIGGER IF NOT EXISTS trg_facility_bookings_no_overlap_insert
BEFORE INSERT ON facility_bookings
WHEN NEW.status IN ('PENDING_APPROVAL', 'APPROVED')
    AND EXISTS (
        SELECT 1 FROM facility_bookings b
        WHERE b.facility_id = NEW.facility_id
          AND b.booking_date = NEW.booking_date
          AND b.status IN ('PENDING_APPROVAL', 'APPROVED')
          AND (b.slot = NEW.slot OR b.slot = 'FULL_DAY' OR NEW.slot = 'FULL_DAY')
    )
BEGIN
    SELECT RAISE(ABORT, 'This slot is already booked for the selected date');
END;

CREATE TRIGGER IF NOT EXISTS trg_facility_bookings_no_overlap_update
BEFORE UPDATE ON facility_bookings
WHEN NEW.status IN ('PENDING_APPROVAL', 'APPROVED')
    AND EXISTS (
        SELECT 1 FROM facility_bookings b
        WHERE b.id <> NEW.id
          AND b.facility_id = NEW.facility_id
          AND b.booking_date = NEW.booking_date
          AND b.status IN ('PENDING_APPROVAL', 'APPROVED')
          AND (b.slot = NEW.slot OR b.slot = 'FULL_DAY' OR NEW.slot = 'FULL_DAY')
    )
BEGIN
    SELECT RAISE(ABORT, 'This slot is already booked for the selected date');
END;
