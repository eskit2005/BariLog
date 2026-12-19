package com.barilog.repositories;

import com.barilog.entities.SharedFacility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface SharedFacilityRepository extends JpaRepository<SharedFacility, Long> {

    List<SharedFacility> findByBuildingIdOrderByNameAscIdAsc(Long buildingId);

    List<SharedFacility> findByBuildingIdAndActiveTrueOrderByNameAscIdAsc(Long buildingId);

    List<SharedFacility> findByBuildingIdInOrderByBuildingIdAscNameAscIdAsc(Collection<Long> buildingIds);

    List<SharedFacility> findByBuildingIdInAndActiveTrueOrderByBuildingIdAscNameAscIdAsc(Collection<Long> buildingIds);
}
