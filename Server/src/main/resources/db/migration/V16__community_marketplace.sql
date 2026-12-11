-- =============================================================================
-- Migration V16: Resident Community Marketplace (SQLite)
--  - TUTORING:       a resident posts a request for a tutor (class level, preferred
--                    universities BRACU/NSU/DU/BUET, monthly salary). Other residents
--                    apply with their university and a message.
--  - USED_FURNITURE: a resident lists a furniture item with a description and price.
--                    Any other resident in the building can book it.
-- Building managers can hide inappropriate listings.
-- =============================================================================

CREATE TABLE IF NOT EXISTS marketplace_listings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    owner_id BIGINT NOT NULL,
    category VARCHAR(30) NOT NULL,
    title VARCHAR(150) NOT NULL,
    description VARCHAR(1000),
    price DECIMAL(10, 2) NOT NULL,
    class_level VARCHAR(40),
    preferred_universities VARCHAR(40),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    booked_by_user_id BIGINT,
    booked_at TIMESTAMP,
    moderation_note VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT chk_listing_category CHECK (category IN ('TUTORING', 'USED_FURNITURE')),
    CONSTRAINT chk_listing_status CHECK (status IN ('ACTIVE', 'BOOKED', 'CLOSED', 'HIDDEN')),
    CONSTRAINT chk_listing_price CHECK (price >= 0),
    CONSTRAINT fk_listing_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_listing_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_listing_booker FOREIGN KEY (booked_by_user_id) REFERENCES users(id) ON DELETE SET NULL
);

-- Tutor applications (tutoring listings only)
CREATE TABLE IF NOT EXISTS listing_responses (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    listing_id BIGINT NOT NULL,
    responder_id BIGINT NOT NULL,
    tutor_university VARCHAR(10) NOT NULL,
    message VARCHAR(500) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_listing_response UNIQUE (listing_id, responder_id),
    CONSTRAINT chk_tutor_university CHECK (tutor_university IN ('BRACU', 'NSU', 'DU', 'BUET')),
    CONSTRAINT fk_response_listing FOREIGN KEY (listing_id) REFERENCES marketplace_listings(id) ON DELETE CASCADE,
    CONSTRAINT fk_response_responder FOREIGN KEY (responder_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_listings_building_status ON marketplace_listings(building_id, status);
CREATE INDEX IF NOT EXISTS idx_responses_listing ON listing_responses(listing_id);
