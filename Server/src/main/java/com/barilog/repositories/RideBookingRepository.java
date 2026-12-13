package com.barilog.repositories;

import com.barilog.entities.RideBooking;
import com.barilog.entities.RideBookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RideBookingRepository extends JpaRepository<RideBooking, Long> {

    List<RideBooking> findByRideIdOrderByCreatedAtAsc(Long rideId);

    long countByRideIdAndStatus(Long rideId, RideBookingStatus status);

    Optional<RideBooking> findByRideIdAndRiderIdAndStatus(Long rideId, Long riderId, RideBookingStatus status);

    // Notifications: rides I booked
    List<RideBooking> findByRiderId(Long riderId);
}
