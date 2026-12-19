package com.barilog.repositories;

import com.barilog.entities.Parcel;
import com.barilog.entities.ParcelStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ParcelRepository extends JpaRepository<Parcel, Long> {

    List<Parcel> findByResidentIdOrderByReceivedAtDescIdDesc(Long residentId);

    List<Parcel> findByBuildingIdInOrderByReceivedAtDescIdDesc(Collection<Long> buildingIds);

    // Used to keep every uncollected pickup code unique within a building
    boolean existsByBuildingIdAndPickupCodeAndStatus(Long buildingId, String pickupCode, ParcelStatus status);

    List<Parcel> findByBuildingIdInAndPickupCodeAndStatus(Collection<Long> buildingIds, String pickupCode,
                                                          ParcelStatus status);
}
