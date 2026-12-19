-- =============================================================================
-- Migration V22: Maintenance Complaint and Ticketing System (Feature 09) (SQLite)
-- Residents raise tickets for their flat or a common area. Managers/admins
-- assign them to maintenance staff and move them through the status lifecycle.
-- Photos are stored as BLOBs in maintenance_ticket_photo_data.
-- =============================================================================

CREATE TABLE IF NOT EXISTS maintenance_tickets (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    apartment_id BIGINT,
    unit_number_snapshot VARCHAR(30),
    location_type VARCHAR(20) NOT NULL DEFAULT 'FLAT',
    location_details VARCHAR(200),
    raised_by_user_id BIGINT NOT NULL,
    category VARCHAR(20) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    status_note VARCHAR(500),
    assigned_to_user_id BIGINT,
    resolved_at TIMESTAMP,
    closed_at TIMESTAMP,
    closed_by_user_id BIGINT,
    reopened_at TIMESTAMP,
    reopened_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ticket_location CHECK (location_type IN ('FLAT', 'COMMON_AREA')),
    CONSTRAINT chk_ticket_category CHECK (category IN ('PLUMBING', 'ELECTRICAL', 'ELEVATOR', 'MASONRY', 'PESTS', 'OTHER')),
    CONSTRAINT chk_ticket_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    CONSTRAINT chk_ticket_status CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'RESOLVED', 'CLOSED', 'REOPENED')),
    CONSTRAINT fk_ticket_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE SET NULL,
    CONSTRAINT fk_ticket_raised_by FOREIGN KEY (raised_by_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_assigned_to FOREIGN KEY (assigned_to_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_ticket_closed_by FOREIGN KEY (closed_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS maintenance_ticket_photos (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ticket_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    uploaded_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_ticket_photo_ticket FOREIGN KEY (ticket_id) REFERENCES maintenance_tickets(id) ON DELETE CASCADE,
    CONSTRAINT fk_ticket_photo_uploader FOREIGN KEY (uploaded_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS maintenance_ticket_photo_data (
    photo_id BIGINT PRIMARY KEY,
    data BLOB NOT NULL,
    CONSTRAINT fk_ticket_photo_data_photo FOREIGN KEY (photo_id) REFERENCES maintenance_ticket_photos(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_tickets_building_status ON maintenance_tickets(building_id, status);
CREATE INDEX IF NOT EXISTS idx_tickets_raised_by ON maintenance_tickets(raised_by_user_id);
CREATE INDEX IF NOT EXISTS idx_tickets_assigned_to ON maintenance_tickets(assigned_to_user_id);
CREATE INDEX IF NOT EXISTS idx_ticket_photos_ticket ON maintenance_ticket_photos(ticket_id);
