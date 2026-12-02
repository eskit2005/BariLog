package com.barilog.repositories;

import com.barilog.entities.GuestPass;
import com.barilog.entities.GuestPassStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface GuestPassRepository extends JpaRepository<GuestPass, Long> {

    List<GuestPass> findByResidentIdOrderByVisitDateDescIdDesc(Long residentId);

    List<GuestPass> findByBuildingIdInOrderByVisitDateDescIdDesc(Collection<Long> buildingIds);

    // Used to keep every live code unique within a building on a given day
    boolean existsByBuildingIdAndVisitDateAndAccessCodeAndStatus(Long buildingId, LocalDate visitDate,
                                                                 String accessCode, GuestPassStatus status);

    List<GuestPass> findByBuildingIdInAndVisitDateAndAccessCodeAndStatus(Collection<Long> buildingIds, LocalDate visitDate,
                                                                         String accessCode, GuestPassStatus status);
}
