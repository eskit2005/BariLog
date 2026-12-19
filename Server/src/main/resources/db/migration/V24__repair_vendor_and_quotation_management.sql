-- =============================================================================
-- Migration V24: Feature 12 (R12) - Repair Vendor and Quotation Management (SQLite)
-- =============================================================================

-- 1. Isolated R12 attachment metadata + separate BLOB storage (keeps list queries light)
CREATE TABLE IF NOT EXISTS vendor_attachments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    uploaded_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vendor_att_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_vendor_att_uploader FOREIGN KEY (uploaded_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS vendor_attachment_blobs (
    attachment_id BIGINT PRIMARY KEY,
    data BLOB NOT NULL,
    CONSTRAINT fk_vendor_att_blob FOREIGN KEY (attachment_id) REFERENCES vendor_attachments(id) ON DELETE CASCADE
);

-- 2. Approved repair & maintenance vendor directory (building-scoped)
CREATE TABLE IF NOT EXISTS vendor_profiles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    name VARCHAR(150) NOT NULL,
    company_name VARCHAR(150),
    trade_specialty VARCHAR(100) NOT NULL,
    contact_person VARCHAR(150),
    phone_number VARCHAR(40) NOT NULL,
    email VARCHAR(150),
    address VARCHAR(255),
    rating NUMERIC(2, 1) CHECK (rating IS NULL OR (rating >= 1.0 AND rating <= 5.0)),
    is_approved BOOLEAN NOT NULL DEFAULT 1,
    notes TEXT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vendor_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_vendor_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_vendor_building_name
    ON vendor_profiles(building_id, LOWER(name));
CREATE INDEX IF NOT EXISTS idx_vendor_profiles_building
    ON vendor_profiles(building_id);

-- 3. Repair job reference / grouping for soliciting and comparing vendor quotations
CREATE TABLE IF NOT EXISTS repair_jobs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    title VARCHAR(180) NOT NULL,
    equipment_name VARCHAR(150),
    description TEXT,
    work_order_id BIGINT,
    incident_id BIGINT,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_repair_job_status CHECK (status IN ('OPEN', 'AWARDED', 'CLOSED')),
    CONSTRAINT fk_repair_job_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_repair_job_wo FOREIGN KEY (work_order_id) REFERENCES preventive_work_orders(id) ON DELETE SET NULL,
    CONSTRAINT fk_repair_job_incident FOREIGN KEY (incident_id) REFERENCES incidents(id) ON DELETE SET NULL,
    CONSTRAINT fk_repair_job_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_repair_jobs_building
    ON repair_jobs(building_id);

-- 4. Vendor quotations submitted for repair jobs (at most one AWARDED per job)
CREATE TABLE IF NOT EXISTS quotations (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    repair_job_id BIGINT NOT NULL,
    vendor_id BIGINT NOT NULL,
    quoted_amount NUMERIC(12, 2) NOT NULL CHECK (quoted_amount > 0),
    quotation_date DATE NOT NULL,
    valid_until DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    evaluation_notes TEXT,
    document_attachment_id BIGINT,
    awarded_date DATE,
    award_notes TEXT,
    awarded_by_user_id BIGINT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_quotation_status CHECK (status IN ('PENDING', 'SUBMITTED', 'AWARDED', 'REJECTED')),
    CONSTRAINT chk_quotation_validity CHECK (valid_until IS NULL OR valid_until >= quotation_date),
    CONSTRAINT fk_quotation_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_quotation_job FOREIGN KEY (repair_job_id) REFERENCES repair_jobs(id) ON DELETE CASCADE,
    CONSTRAINT fk_quotation_vendor FOREIGN KEY (vendor_id) REFERENCES vendor_profiles(id) ON DELETE RESTRICT,
    CONSTRAINT fk_quotation_doc FOREIGN KEY (document_attachment_id) REFERENCES vendor_attachments(id) ON DELETE SET NULL,
    CONSTRAINT fk_quotation_awarded_by FOREIGN KEY (awarded_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_quotation_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_quotation_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_quotation_one_awarded_per_job
    ON quotations(repair_job_id)
    WHERE status = 'AWARDED';
CREATE INDEX IF NOT EXISTS idx_quotations_job
    ON quotations(repair_job_id);
CREATE INDEX IF NOT EXISTS idx_quotations_vendor
    ON quotations(vendor_id);

-- 5. Archived vendor invoices and payment receipts
CREATE TABLE IF NOT EXISTS vendor_invoices (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    vendor_id BIGINT NOT NULL,
    repair_job_id BIGINT,
    quotation_id BIGINT,
    invoice_number VARCHAR(100) NOT NULL,
    invoice_date DATE NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    payment_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    payment_date DATE,
    notes TEXT,
    invoice_attachment_id BIGINT,
    receipt_attachment_id BIGINT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_vendor_invoice_payment_status CHECK (payment_status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID')),
    CONSTRAINT fk_vendor_inv_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_vendor_inv_vendor FOREIGN KEY (vendor_id) REFERENCES vendor_profiles(id) ON DELETE RESTRICT,
    CONSTRAINT fk_vendor_inv_job FOREIGN KEY (repair_job_id) REFERENCES repair_jobs(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_inv_quotation FOREIGN KEY (quotation_id) REFERENCES quotations(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_inv_doc FOREIGN KEY (invoice_attachment_id) REFERENCES vendor_attachments(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_inv_receipt FOREIGN KEY (receipt_attachment_id) REFERENCES vendor_attachments(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_inv_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_vendor_inv_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_vendor_invoice_number
    ON vendor_invoices(building_id, LOWER(invoice_number));
CREATE INDEX IF NOT EXISTS idx_vendor_invoices_building
    ON vendor_invoices(building_id, invoice_date);

-- 6. Equipment warranty records
CREATE TABLE IF NOT EXISTS warranty_records (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    equipment_name VARCHAR(150) NOT NULL,
    preventive_schedule_id BIGINT,
    vendor_id BIGINT,
    supplier_name VARCHAR(150),
    warranty_number VARCHAR(100) NOT NULL,
    start_date DATE NOT NULL,
    expiry_date DATE NOT NULL,
    notes TEXT,
    document_attachment_id BIGINT,
    created_by_user_id BIGINT,
    updated_by_user_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_warranty_dates CHECK (expiry_date >= start_date),
    CONSTRAINT fk_warranty_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_warranty_schedule FOREIGN KEY (preventive_schedule_id) REFERENCES preventive_schedules(id) ON DELETE SET NULL,
    CONSTRAINT fk_warranty_vendor FOREIGN KEY (vendor_id) REFERENCES vendor_profiles(id) ON DELETE SET NULL,
    CONSTRAINT fk_warranty_doc FOREIGN KEY (document_attachment_id) REFERENCES vendor_attachments(id) ON DELETE SET NULL,
    CONSTRAINT fk_warranty_creator FOREIGN KEY (created_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT fk_warranty_updater FOREIGN KEY (updated_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX IF NOT EXISTS idx_warranty_building_expiry
    ON warranty_records(building_id, expiry_date);
