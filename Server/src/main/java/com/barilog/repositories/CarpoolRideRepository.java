package com.barilog.repositories;

import com.barilog.entities.CarpoolRide;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface CarpoolRideRepository extends JpaRepository<CarpoolRide, Long> {

    // Upcoming rides of a building (from a date onward)
    List<CarpoolRide> findByBuildingIdAndRideDateGreaterThanEqualOrderByRideDateAscDepartureTimeAsc(Long buildingId, LocalDate from);

    // Notifications: upcoming rides in the buildings I live in
    List<CarpoolRide> findByBuildingIdInAndRideDateGreaterThanEqual(Collection<Long> buildingIds, LocalDate from);

    // Started rides not yet confirmed by a manager (any date, e.g. a trip that runs past midnight)
    List<CarpoolRide> findByBuildingIdAndStartedAtIsNotNullAndCompletedAtIsNull(Long buildingId);

    // Ended rides still waiting for a manager's confirmation (any date)

    List<CarpoolRide> findByBuildingIdInAndEndedAtIsNotNullAndCompletedAtIsNull(Collection<Long> buildingIds);

    // Notifications: my own upcoming rides
    List<CarpoolRide> findByDriverIdAndRideDateGreaterThanEqual(Long driverId, LocalDate from);
}
