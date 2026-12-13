-- =============================================================================
-- Migration V20: CommuteMate manager confirmation (SQLite)
-- After the driver ends a ride, a building manager confirms the trip was
-- successful (Done). A confirmed ride and its notifications are removed
-- from CommuteMate for everyone.
-- =============================================================================

ALTER TABLE carpool_rides ADD COLUMN completed_at TIMESTAMP;
