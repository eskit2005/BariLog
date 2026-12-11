-- =============================================================================
-- Migration V15: Feature 03 - Digital Document Repository (SQLite)
-- Managers upload official building files (PDF or image), categorise them,
-- mark them Public (residents can see) or Manager Only (confidential), and
-- track expiry dates. File bytes are kept in document_files so listing
-- documents never loads the files themselves.
-- =============================================================================

CREATE TABLE IF NOT EXISTS document_categories (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(100) NOT NULL UNIQUE,
    description VARCHAR(255)
);

INSERT OR IGNORE INTO document_categories (name, description) VALUES
('Building Bylaws', 'Official building rules and bylaws'),
('Lease Agreements', 'Executed tenancy and lease agreements'),
('Vendor Contracts', 'Service contracts with vendors and agencies'),
('Public Notices', 'Official circulars kept for the record'),
('Insurance Certificates', 'Building insurance policies and certificates'),
('Licenses & Safety Certificates', 'Lift licence, fire safety and other permits'),
('Meeting Minutes', 'Committee and AGM minutes');

CREATE TABLE IF NOT EXISTS documents (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    category_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(500),
    access_level VARCHAR(20) NOT NULL DEFAULT 'MANAGER_ONLY',
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    expiry_date DATE,
    is_archived BOOLEAN NOT NULL DEFAULT 0,
    uploaded_by_user_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT chk_document_access CHECK (access_level IN ('PUBLIC', 'MANAGER_ONLY')),
    CONSTRAINT fk_document_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_document_category FOREIGN KEY (category_id) REFERENCES document_categories(id) ON DELETE RESTRICT,
    CONSTRAINT fk_document_uploader FOREIGN KEY (uploaded_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS document_files (
    document_id BIGINT PRIMARY KEY,
    data BLOB NOT NULL,
    CONSTRAINT fk_document_file FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_documents_building ON documents(building_id);
CREATE INDEX IF NOT EXISTS idx_documents_expiry ON documents(expiry_date);
