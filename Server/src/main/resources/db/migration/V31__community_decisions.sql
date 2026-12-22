-- =============================================================================
-- Migration V31: Feature 16 - Notices, Polls, and Community Decisions (Chunk 3)
-- Building-scoped AGM minutes and binding resolutions with read confirmations.
-- =============================================================================

CREATE TABLE IF NOT EXISTS community_decisions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    meeting_date DATE NOT NULL,
    minutes TEXT NOT NULL,
    resolution TEXT NOT NULL,
    created_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_decision_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_decision_created_by FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS decision_receipts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    decision_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    read_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_decision_receipt UNIQUE (decision_id, user_id),
    CONSTRAINT fk_decision_receipt_decision FOREIGN KEY (decision_id) REFERENCES community_decisions(id) ON DELETE CASCADE,
    CONSTRAINT fk_decision_receipt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_decisions_building ON community_decisions(building_id);
CREATE INDEX IF NOT EXISTS idx_decision_receipts_decision ON decision_receipts(decision_id);
