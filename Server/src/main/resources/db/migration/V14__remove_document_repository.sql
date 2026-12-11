-- =============================================================================
-- Migration V14: Remove the old Feature 03 tables (SQLite)
-- The Documents & Repository page (building rules, notices, complaints,
-- maintenance agreements) has been removed from the app. V3 stays in place
-- because Flyway has already applied it on every database; this drops its tables.
-- Complaints and notices will be rebuilt under Features 09 and 16.
-- =============================================================================

DROP TABLE IF EXISTS maintenance_agreements;
DROP TABLE IF EXISTS complaints;
DROP TABLE IF EXISTS notices;
DROP TABLE IF EXISTS building_rules;
