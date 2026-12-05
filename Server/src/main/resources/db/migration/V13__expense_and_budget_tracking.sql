-- =============================================================================
-- Migration V13: Feature 07 (R7) - Expense and Budget Tracking (SQLite)
-- =============================================================================
-- Note on foreign-key semantics:
--   * budget_categories.building_id uses ON DELETE CASCADE so a building with
--     only seeded categories (and zero allocations/expenses) can still be deleted.
--   * budget_allocations.building_id, expenses.building_id, and category_id FKs
--     use ON DELETE RESTRICT to preserve historical financial records.

-- 1. Operational expense categories (building-scoped)
CREATE TABLE IF NOT EXISTS budget_categories (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    is_default BOOLEAN NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT 1,
    created_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_budget_category_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_budget_category_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_budget_category_building_name
    ON budget_categories(building_id, LOWER(name));
CREATE INDEX IF NOT EXISTS idx_budget_categories_building_id
    ON budget_categories(building_id);

-- Seed the 5 required default operational categories for any existing buildings
INSERT OR IGNORE INTO budget_categories (building_id, name, description, is_default, is_active)
SELECT b.id, d.name, d.description, 1, 1
FROM buildings b
CROSS JOIN (
    SELECT 'Cleaning' AS name, 'Common area cleaning and sanitation' AS description
    UNION ALL SELECT 'Security Payroll', 'Security staff wages and shift allowances'
    UNION ALL SELECT 'Generator Fuel', 'Diesel and fuel for backup power generators'
    UNION ALL SELECT 'Elevator Maintenance', 'Lift servicing, parts, and safety inspections'
    UNION ALL SELECT 'General Repairs', 'Routine building plumbing, electrical, and civil repairs'
) d;

-- 2. Monthly and annual budget allocations per building & category
CREATE TABLE IF NOT EXISTS budget_allocations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    period_type VARCHAR(20) NOT NULL,
    budget_year INT NOT NULL,
    budget_month INT,
    allocated_amount NUMERIC(12, 2) NOT NULL CHECK (allocated_amount >= 0),
    notes TEXT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_budget_alloc_period_type CHECK (period_type IN ('MONTHLY', 'ANNUAL')),
    CONSTRAINT chk_budget_alloc_year CHECK (budget_year BETWEEN 2000 AND 2100),
    CONSTRAINT chk_budget_alloc_month CHECK (budget_month IS NULL OR (budget_month BETWEEN 1 AND 12)),
    CONSTRAINT chk_budget_alloc_period_month CHECK (
        (period_type = 'MONTHLY' AND budget_month IS NOT NULL)
        OR (period_type = 'ANNUAL' AND budget_month IS NULL)
    ),
    CONSTRAINT fk_budget_alloc_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE RESTRICT,
    CONSTRAINT fk_budget_alloc_category FOREIGN KEY (category_id) REFERENCES budget_categories(id) ON DELETE RESTRICT,
    CONSTRAINT fk_budget_alloc_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_budget_alloc_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_budget_alloc_monthly
    ON budget_allocations(building_id, category_id, budget_year, budget_month)
    WHERE period_type = 'MONTHLY';

CREATE UNIQUE INDEX IF NOT EXISTS uq_budget_alloc_annual
    ON budget_allocations(building_id, category_id, budget_year)
    WHERE period_type = 'ANNUAL';

CREATE INDEX IF NOT EXISTS idx_budget_allocations_lookup
    ON budget_allocations(building_id, period_type, budget_year, budget_month);

-- 3. Operational expense records (with vendor details and voucher reference metadata)
CREATE TABLE IF NOT EXISTS expenses (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    expense_date DATE NOT NULL,
    description VARCHAR(255) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    vendor_name VARCHAR(150),
    vendor_contact VARCHAR(150),
    voucher_number VARCHAR(100),
    voucher_date DATE,
    notes TEXT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_expense_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE RESTRICT,
    CONSTRAINT fk_expense_category FOREIGN KEY (category_id) REFERENCES budget_categories(id) ON DELETE RESTRICT,
    CONSTRAINT fk_expense_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_expense_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_expenses_building_date
    ON expenses(building_id, expense_date);
CREATE INDEX IF NOT EXISTS idx_expenses_category_id
    ON expenses(category_id);
