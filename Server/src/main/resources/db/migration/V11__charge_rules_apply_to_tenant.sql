-- =============================================================================
-- Migration V11: a charge rule can bill the tenant, the owner, or both (SQLite)
-- =============================================================================
-- Feature 05/06 follow-up:
--   * charge_rules.apply_to_tenant is the "Charge flat tenant" option, the
--     counterpart of apply_to_owner. They are independent: a rule bills the
--     occupant (tenant) only, the flat owner only, or both on two separate bills.
--   * Existing rules keep billing the occupant, so apply_to_tenant defaults to 1.
--     A rule that was owner-only stays owner-only when it is edited; the manager
--     clears the tenant flag for it.

ALTER TABLE charge_rules ADD COLUMN apply_to_tenant BOOLEAN NOT NULL DEFAULT 1;
