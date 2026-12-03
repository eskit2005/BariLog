-- =============================================================================
-- Migration V8: Feature 08 - Financial Transparency Dashboard (SQLite)
-- =============================================================================

-- 1. Building Sinking Fund & Reserve Fund Balances
CREATE TABLE IF NOT EXISTS building_reserve_funds (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL UNIQUE,
    sinking_fund_balance NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (sinking_fund_balance >= 0),
    reserve_fund_balance NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (reserve_fund_balance >= 0),
    monthly_sinking_contribution NUMERIC(12, 2) NOT NULL DEFAULT 0.00 CHECK (monthly_sinking_contribution >= 0),
    notes TEXT,
    updated_by_id BIGINT,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_reserve_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_reserve_updated_by FOREIGN KEY (updated_by_id) REFERENCES users(id) ON DELETE SET NULL
);

-- 2. Approved Building Income & Expense Ledger Entries
CREATE TABLE IF NOT EXISTS financial_records (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    entry_type VARCHAR(20) NOT NULL,
    approval_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED',
    category VARCHAR(60) NOT NULL,
    title VARCHAR(180) NOT NULL,
    vendor_or_source VARCHAR(150),
    amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    record_month DATE NOT NULL,
    entry_date DATE NOT NULL,
    notes TEXT,
    approved_by_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_financial_entry_type CHECK (entry_type IN ('INCOME', 'EXPENSE')),
    CONSTRAINT chk_financial_approval_status CHECK (approval_status IN ('APPROVED', 'PENDING', 'REJECTED')),
    CONSTRAINT fk_financial_record_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_financial_record_approver FOREIGN KEY (approved_by_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_financial_records_building_month ON financial_records(building_id, record_month);
CREATE INDEX IF NOT EXISTS idx_financial_records_status ON financial_records(approval_status);
