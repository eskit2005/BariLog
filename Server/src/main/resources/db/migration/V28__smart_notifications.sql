-- =============================================================================
-- Migration V28: Smart Notifications and Reminders (Feature 18) (SQLite)
-- Stores user-scoped notifications (unpaid bills, upcoming maintenance,
-- booking confirmations, visitor arrivals, unresolved complaints) and
-- per-user notification preferences.
-- =============================================================================

CREATE TABLE IF NOT EXISTS notifications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id BIGINT NOT NULL,
    building_id BIGINT,
    category VARCHAR(40) NOT NULL,
    title VARCHAR(180) NOT NULL,
    message VARCHAR(600) NOT NULL,
    action_url VARCHAR(255),
    reference_key VARCHAR(120),
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    is_read INTEGER NOT NULL DEFAULT 0,
    read_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_notif_category CHECK (
        category IN (
            'UNPAID_BILL',
            'UPCOMING_MAINTENANCE',
            'BOOKING_CONFIRMATION',
            'VISITOR_ARRIVAL',
            'UNRESOLVED_COMPLAINT',
            'GENERAL'
        )
    ),
    CONSTRAINT chk_notif_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_notif_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS notification_preferences (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id BIGINT NOT NULL UNIQUE,
    unpaid_bills INTEGER NOT NULL DEFAULT 1,
    upcoming_maintenance INTEGER NOT NULL DEFAULT 1,
    booking_confirmations INTEGER NOT NULL DEFAULT 1,
    visitor_arrivals INTEGER NOT NULL DEFAULT 1,
    unresolved_complaints INTEGER NOT NULL DEFAULT 1,
    email_digest INTEGER NOT NULL DEFAULT 0,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_pref_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_read_created
    ON notifications(user_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user_ref
    ON notifications(user_id, reference_key);
