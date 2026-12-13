-- =============================================================================
-- Migration V18: CommuteMate - resident carpooling (SQLite)
-- A resident with a car posts a ride for TOMORROW (posting closes at 11:59 PM
-- the day before). Other residents of the building book a seat with their
-- phone number; booking is instant while seats remain.
-- =============================================================================

CREATE TABLE IF NOT EXISTS carpool_rides (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    building_id BIGINT NOT NULL,
    driver_id BIGINT NOT NULL,
    pickup VARCHAR(150) NOT NULL,
    destination VARCHAR(150) NOT NULL,
    ride_date DATE NOT NULL,
    departure_time VARCHAR(5) NOT NULL,
    total_seats INTEGER NOT NULL,
    fare DECIMAL(10, 2) NOT NULL,
    car_number VARCHAR(30) NOT NULL,
    driver_phone VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    moderation_note VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT chk_ride_status CHECK (status IN ('OPEN', 'FULL', 'CLOSED', 'HIDDEN')),
    CONSTRAINT chk_ride_seats CHECK (total_seats BETWEEN 1 AND 6),
    CONSTRAINT chk_ride_fare CHECK (fare >= 0),
    CONSTRAINT fk_ride_building FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE,
    CONSTRAINT fk_ride_driver FOREIGN KEY (driver_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS ride_bookings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ride_id BIGINT NOT NULL,
    rider_id BIGINT NOT NULL,
    phone VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    cancelled_at TIMESTAMP,
    CONSTRAINT chk_booking_status CHECK (status IN ('BOOKED', 'CANCELLED')),
    CONSTRAINT fk_booking_ride FOREIGN KEY (ride_id) REFERENCES carpool_rides(id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_rider FOREIGN KEY (rider_id) REFERENCES users(id) ON DELETE CASCADE
);

-- One active seat per rider per ride
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_booking ON ride_bookings(ride_id, rider_id) WHERE status = 'BOOKED';
CREATE INDEX IF NOT EXISTS idx_rides_building_date ON carpool_rides(building_id, ride_date);
CREATE INDEX IF NOT EXISTS idx_bookings_rider ON ride_bookings(rider_id);
