-- =============================================================================
-- Migration V19: CommuteMate ride progress (SQLite)
-- The driver marks a ride as started, then as ended on reaching the destination.
-- An ended ride is removed from CommuteMate for everyone.
-- =============================================================================

ALTER TABLE carpool_rides ADD COLUMN started_at TIMESTAMP;
ALTER TABLE carpool_rides ADD COLUMN ended_at TIMESTAMP;
