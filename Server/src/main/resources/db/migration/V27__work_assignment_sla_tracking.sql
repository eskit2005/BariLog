-- =============================================================================
-- Migration V27: Work Assignment and SLA Tracking (Feature 10) (SQLite)
-- Extends maintenance_tickets with SLA deadlines, assignment timestamps,
-- and escalation tracking for overdue / critical tickets.
-- =============================================================================

ALTER TABLE maintenance_tickets ADD COLUMN sla_deadline TIMESTAMP;
ALTER TABLE maintenance_tickets ADD COLUMN assigned_at TIMESTAMP;
ALTER TABLE maintenance_tickets ADD COLUMN escalated INTEGER NOT NULL DEFAULT 0;
ALTER TABLE maintenance_tickets ADD COLUMN escalated_at TIMESTAMP;
ALTER TABLE maintenance_tickets ADD COLUMN escalation_level INTEGER NOT NULL DEFAULT 0;
ALTER TABLE maintenance_tickets ADD COLUMN escalation_note VARCHAR(500);

CREATE INDEX IF NOT EXISTS idx_tickets_sla_deadline ON maintenance_tickets(sla_deadline);
CREATE INDEX IF NOT EXISTS idx_tickets_escalated ON maintenance_tickets(escalated);
