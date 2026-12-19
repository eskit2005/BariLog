-- =============================================================================
-- Migration V21: Parcel and Delivery Register (Feature 15) (SQLite)
-- Security logs parcels at the gate for a flat's current resident. Each parcel
-- gets a 4-digit pickup code that only the resident sees. Security enters the
-- code the resident gives to mark the parcel as collected.
-- =============================================================================

CREATE TABLE IF NOT EXISTS parcels (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    apartment_id BIGINT NOT NULL,
    unit_number_snapshot VARCHAR(30) NOT NULL,
    resident_id BIGINT NOT NULL,
    courier_name VARCHAR(120) NOT NULL,
    description VARCHAR(255),
    pickup_code VARCHAR(4),
    status VARCHAR(20) NOT NULL DEFAULT 'RECEIVED',
    logged_by_user_id BIGINT,
    received_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    collected_by_user_id BIGINT,
    collected_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_parcel_status CHECK (status IN ('RECEIVED', 'COLLECTED')),
    CONSTRAINT fk_parcel_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_parcel_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE CASCADE,
    CONSTRAINT fk_parcel_resident FOREIGN KEY (resident_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_parcel_logger FOREIGN KEY (logged_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_parcel_collector FOREIGN KEY (collected_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_parcels_building_status ON parcels(building_id, status);
CREATE INDEX IF NOT EXISTS idx_parcels_resident ON parcels(resident_id);
CREATE INDEX IF NOT EXISTS idx_parcels_pickup_code ON parcels(building_id, pickup_code);
