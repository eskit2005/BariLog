package com.barilog.repositories;

import com.barilog.entities.FacilityBooking;
import com.barilog.entities.FacilityBookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface FacilityBookingRepository extends JpaRepository<FacilityBooking, Long> {

    List<FacilityBooking> findByFacilityIdAndBookingDateAndStatusIn(
            Long facilityId, LocalDate bookingDate, Collection<FacilityBookingStatus> statuses);

    List<FacilityBooking> findByFacilityIdAndBookingDateBetweenAndStatusInOrderByBookingDateAscSlotAsc(
            Long facilityId, LocalDate from, LocalDate to, Collection<FacilityBookingStatus> statuses);

    List<FacilityBooking> findByBookedByIdOrderByBookingDateDescCreatedAtDescIdDesc(Long bookedById);

    List<FacilityBooking> findByFacilityBuildingIdInOrderByBookingDateDescCreatedAtDescIdDesc(Collection<Long> buildingIds);

    List<FacilityBooking> findByBookedByIdAndFacilityBuildingIdAndBookingDateBetweenAndStatusIn(
            Long bookedById, Long buildingId, LocalDate from, LocalDate to, Collection<FacilityBookingStatus> statuses);
}
