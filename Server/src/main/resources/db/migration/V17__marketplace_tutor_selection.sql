-- =============================================================================
-- Migration V17: Community Marketplace - choosing a tutor
-- Each tutor application gets a status. When the resident who posted a tutor
-- request selects one applicant, that application becomes SELECTED, the others
-- NOT_SELECTED, and the request closes. decided_at drives applicant notifications.
-- =============================================================================

ALTER TABLE listing_responses ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    CHECK (status IN ('PENDING', 'SELECTED', 'NOT_SELECTED'));

ALTER TABLE listing_responses ADD COLUMN decided_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_responses_responder ON listing_responses(responder_id);
