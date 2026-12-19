-- =============================================================================
-- Migration V22: Incident and Emergency Reporting (Feature 17) (SQLite)
-- Building users report an incident (water leakage, power failure, security
-- concern, other). Managers of that building mark it resolved.
-- No alerts are sent here: IncidentService publishes IncidentReportedEvent and
-- IncidentResolvedEvent for the notifications feature (Feature 18) to listen to.
-- =============================================================================

CREATE TABLE IF NOT EXISTS incidents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    apartment_id BIGINT,
    unit_number_snapshot VARCHAR(30),
    reporter_id BIGINT NOT NULL,
    type VARCHAR(30) NOT NULL,
    note VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    resolved_by_user_id BIGINT,
    resolved_at TIMESTAMP,
    resolution_note VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_incident_type CHECK (type IN ('WATER_LEAKAGE', 'POWER_FAILURE', 'SECURITY_CONCERN', 'OTHER')),
    CONSTRAINT chk_incident_status CHECK (status IN ('OPEN', 'RESOLVED')),
    CONSTRAINT fk_incident_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_incident_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE SET NULL,
    CONSTRAINT fk_incident_reporter FOREIGN KEY (reporter_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_incident_resolver FOREIGN KEY (resolved_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_incidents_building_status ON incidents(building_id, status);
CREATE INDEX IF NOT EXISTS idx_incidents_reporter ON incidents(reporter_id);
