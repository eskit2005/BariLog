-- =============================================================================
-- Migration V10: owner-isolated charges and payer-split bills (SQLite)
-- =============================================================================
-- Feature 05/06 follow-up:
--   * charge_rules.apply_to_owner is the "Charge flat owner" option (parallel to
--     apply_to_vacant): when set, that rule is billed to the flat owner.
--   * service_charges.payer_type separates the occupant's bill (RESIDENT) from the
--     flat owner's bill (OWNER), so tenants can pay their own dues and owner-flagged
--     rules bill only the owner.
--   * The uniqueness rule becomes one bill per apartment + month + payer.
--
-- SQLite cannot drop or replace a table constraint, so service_charges is rebuilt
-- with the new unique rule. Child tables are backed up as plain tables, then
-- recreated with their original foreign keys after the parent is rebuilt, so no
-- row is lost and no ON DELETE CASCADE fires.

-- 1. charge_rules: add the "Charge flat owner" option
CREATE TABLE charge_rules_v10 (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    rule_type VARCHAR(30) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    apply_to_vacant BOOLEAN NOT NULL DEFAULT 1,
    apply_to_owner BOOLEAN NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_charge_rule_type CHECK (rule_type IN ('FIXED', 'PER_SQFT', 'SHARED_UTILITY')),
    CONSTRAINT fk_charge_rule_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE
);

INSERT INTO charge_rules_v10 (id, building_id, name, rule_type, amount,
                              apply_to_vacant, apply_to_owner, is_active, created_at, updated_at)
SELECT id, building_id, name, rule_type, amount,
       apply_to_vacant, 0, is_active, created_at, updated_at
FROM charge_rules;

DROP TABLE charge_rules;
ALTER TABLE charge_rules_v10 RENAME TO charge_rules;

CREATE INDEX IF NOT EXISTS idx_charge_rules_building_id ON charge_rules(building_id);

-- 2. New parent table (IDs preserved so existing children stay attached)
CREATE TABLE service_charges_v10 (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    apartment_id BIGINT NOT NULL,
    billing_month DATE NOT NULL,
    payer_type VARCHAR(20) NOT NULL DEFAULT 'RESIDENT',
    total_amount NUMERIC(12, 2) NOT NULL CHECK (total_amount >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    generated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_charge_apartment_month_payer UNIQUE (apartment_id, billing_month, payer_type),
    CONSTRAINT chk_service_charge_status CHECK (status IN ('PENDING', 'PAID', 'CANCELLED')),
    CONSTRAINT chk_service_charge_payer CHECK (payer_type IN ('RESIDENT', 'OWNER')),
    CONSTRAINT fk_service_charge_apartment FOREIGN KEY (apartment_id) REFERENCES apartments(id) ON DELETE RESTRICT
);

INSERT INTO service_charges_v10 (id, apartment_id, billing_month, payer_type, total_amount, status, generated_at)
SELECT id, apartment_id, billing_month, 'RESIDENT', total_amount, status, generated_at
FROM service_charges;

-- 3. Preserve child rows without constraints
CREATE TABLE service_charge_items_v10 AS SELECT * FROM service_charge_items;
CREATE TABLE bill_payments_v10 AS SELECT * FROM bill_payments;
CREATE TABLE bill_payment_slips_v10 AS SELECT * FROM bill_payment_slips;

-- 4. Drop children, then the old parent, and promote the new parent table
DROP TABLE bill_payment_slips;
DROP TABLE bill_payments;
DROP TABLE service_charge_items;
DROP TABLE service_charges;

ALTER TABLE service_charges_v10 RENAME TO service_charges;

-- 5. Recreate children exactly as V5/V9 (constraints restored)
CREATE TABLE service_charge_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    service_charge_id BIGINT NOT NULL,
    rule_name VARCHAR(150) NOT NULL,
    rule_type VARCHAR(30) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount >= 0),
    CONSTRAINT fk_charge_item_charge FOREIGN KEY (service_charge_id) REFERENCES service_charges(id) ON DELETE CASCADE
);

CREATE TABLE bill_payments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    service_charge_id BIGINT NOT NULL,
    paid_by_user_id BIGINT,
    payment_method VARCHAR(30) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    transaction_reference VARCHAR(120),
    slip_file_name VARCHAR(255),
    slip_content_type VARCHAR(100),
    notes TEXT,
    verification_note TEXT,
    verified_by_user_id BIGINT,
    receipt_number VARCHAR(60) UNIQUE,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    verified_at TIMESTAMP,
    CONSTRAINT chk_bill_payment_method CHECK (
        payment_method IN ('ONLINE_SIMULATION', 'BANK_TRANSFER', 'BKASH', 'NAGAD', 'CASH', 'CHEQUE')
    ),
    CONSTRAINT chk_bill_payment_status CHECK (
        status IN ('PENDING_VERIFICATION', 'VERIFIED', 'REJECTED')
    ),
    CONSTRAINT fk_bill_payment_charge FOREIGN KEY (service_charge_id) REFERENCES service_charges(id) ON DELETE CASCADE,
    CONSTRAINT fk_bill_payment_payer FOREIGN KEY (paid_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_bill_payment_verifier FOREIGN KEY (verified_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE bill_payment_slips (
    payment_id BIGINT PRIMARY KEY,
    data BLOB NOT NULL,
    CONSTRAINT fk_payment_slip_payment FOREIGN KEY (payment_id) REFERENCES bill_payments(id) ON DELETE CASCADE
);

-- 6. Restore child rows
INSERT INTO service_charge_items (id, service_charge_id, rule_name, rule_type, amount)
SELECT id, service_charge_id, rule_name, rule_type, amount FROM service_charge_items_v10;

INSERT INTO bill_payments (id, service_charge_id, paid_by_user_id, payment_method, amount, status,
                           transaction_reference, slip_file_name, slip_content_type, notes,
                           verification_note, verified_by_user_id, receipt_number, submitted_at, verified_at)
SELECT id, service_charge_id, paid_by_user_id, payment_method, amount, status,
       transaction_reference, slip_file_name, slip_content_type, notes,
       verification_note, verified_by_user_id, receipt_number, submitted_at, verified_at
FROM bill_payments_v10;

INSERT INTO bill_payment_slips (payment_id, data)
SELECT payment_id, data FROM bill_payment_slips_v10;

-- 7. Drop backups and restore indexes
DROP TABLE service_charge_items_v10;
DROP TABLE bill_payments_v10;
DROP TABLE bill_payment_slips_v10;

CREATE INDEX IF NOT EXISTS idx_service_charges_billing_month ON service_charges(billing_month);
CREATE INDEX IF NOT EXISTS idx_service_charges_payer_type ON service_charges(payer_type);
CREATE INDEX IF NOT EXISTS idx_charge_items_charge_id ON service_charge_items(service_charge_id);
CREATE INDEX IF NOT EXISTS idx_bill_payments_charge_id ON bill_payments(service_charge_id);
CREATE INDEX IF NOT EXISTS idx_bill_payments_status ON bill_payments(status);
