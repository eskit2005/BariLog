-- =============================================================================
-- Migration V29: Feature 16 - Notices, Polls, and Community Decisions (Chunk 1)
-- Building-scoped digital noticeboard with categories and per-user read receipts.
-- =============================================================================

CREATE TABLE IF NOT EXISTS notices (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    body TEXT NOT NULL,
    category VARCHAR(20) NOT NULL,
    expires_at TIMESTAMP,
    archived BOOLEAN NOT NULL DEFAULT 0,
    created_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_notice_category CHECK (category IN ('URGENT', 'GENERAL', 'AGM', 'SOCIAL')),
    CONSTRAINT fk_notice_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_notice_created_by FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS notice_receipts (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    notice_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    read_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_notice_receipt UNIQUE (notice_id, user_id),
    CONSTRAINT fk_receipt_notice FOREIGN KEY (notice_id) REFERENCES notices(id) ON DELETE CASCADE,
    CONSTRAINT fk_receipt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_notices_building ON notices(building_id);
CREATE INDEX IF NOT EXISTS idx_notice_receipts_notice ON notice_receipts(notice_id);
