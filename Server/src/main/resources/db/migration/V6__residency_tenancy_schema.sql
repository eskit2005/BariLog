-- =============================================================================
-- Migration V6: Feature 02 - Residency & Tenancy Management (SQLite)
-- =============================================================================

-- 1. R2 Resident profile extension (links a Resident user to a building and
--    stores only fields not already present on users/resident)
CREATE TABLE IF NOT EXISTS resident_profiles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    resident_id BIGINT NOT NULL,
    building_id BIGINT NOT NULL,
    date_of_birth DATE,
    permanent_address VARCHAR(255),
    created_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_resident_profile_building UNIQUE (resident_id, building_id),
    CONSTRAINT fk_res_profile_resident FOREIGN KEY (resident_id) REFERENCES resident(id) ON DELETE CASCADE,
    CONSTRAINT fk_res_profile_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE RESTRICT,
    CONSTRAINT fk_res_profile_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_resident_profiles_building ON resident_profiles(building_id);
CREATE INDEX IF NOT EXISTS idx_resident_profiles_resident ON resident_profiles(resident_id);

-- 2. Tenancy agreements (active agreements and archived historical records)
CREATE TABLE IF NOT EXISTS tenancy_agreements (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    apartment_id BIGINT,
    unit_number_snapshot VARCHAR(30) NOT NULL,
    resident_profile_id BIGINT NOT NULL,
    resident_classification VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    commencement_date DATE NOT NULL,
    expiry_date DATE,
    monthly_rent NUMERIC(12, 2),
    security_deposit NUMERIC(12, 2),
    rental_terms TEXT,
    move_in_inspection_date DATE,
    move_in_inspection_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    move_in_inspection_notes TEXT,
    move_out_inspection_date DATE,
    move_out_inspection_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    move_out_inspection_notes TEXT,
    termination_date DATE,
    termination_reason TEXT,
    archived_at TIMESTAMP,
    created_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tenancy_classification CHECK (resident_classification IN ('OWNER', 'TENANT')),
    CONSTRAINT chk_tenancy_status CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    CONSTRAINT chk_tenancy_dates CHECK (expiry_date IS NULL OR expiry_date >= commencement_date),
    CONSTRAINT chk_tenancy_rent CHECK (monthly_rent IS NULL OR monthly_rent >= 0),
    CONSTRAINT chk_tenancy_deposit CHECK (security_deposit IS NULL OR security_deposit >= 0),
    CONSTRAINT chk_move_in_status CHECK (move_in_inspection_status IN ('PENDING', 'SCHEDULED', 'COMPLETED')),
    CONSTRAINT chk_move_out_status CHECK (move_out_inspection_status IN ('PENDING', 'SCHEDULED', 'COMPLETED')),
    CONSTRAINT fk_tenancy_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tenancy_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE SET NULL,
    CONSTRAINT fk_tenancy_profile FOREIGN KEY (resident_profile_id) REFERENCES resident_profiles(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tenancy_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_tenancy_building_status ON tenancy_agreements(building_id, status);
CREATE INDEX IF NOT EXISTS idx_tenancy_apartment ON tenancy_agreements(apartment_id);
CREATE INDEX IF NOT EXISTS idx_tenancy_profile ON tenancy_agreements(resident_profile_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_tenancy_per_apartment
    ON tenancy_agreements(apartment_id)
    WHERE status = 'ACTIVE' AND apartment_id IS NOT NULL;
