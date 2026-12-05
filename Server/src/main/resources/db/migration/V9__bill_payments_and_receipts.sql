-- =============================================================================
-- Migration V9: Feature 06 - Bill Payment and Receipt Management (SQLite)
-- =============================================================================

CREATE TABLE IF NOT EXISTS bill_payments (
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

CREATE INDEX IF NOT EXISTS idx_bill_payments_charge_id ON bill_payments(service_charge_id);
CREATE INDEX IF NOT EXISTS idx_bill_payments_status ON bill_payments(status);

-- Separate binary table so listing bills/payments never pulls BLOBs into memory.
CREATE TABLE IF NOT EXISTS bill_payment_slips (
    payment_id BIGINT PRIMARY KEY,
    data BLOB NOT NULL,
    CONSTRAINT fk_payment_slip_payment FOREIGN KEY (payment_id) REFERENCES bill_payments(id) ON DELETE CASCADE
);
