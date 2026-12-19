package com.barilog.repositories;

import com.barilog.entities.PreventiveSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface PreventiveScheduleRepository extends JpaRepository<PreventiveSchedule, Long> {

    List<PreventiveSchedule> findByBuildingIdOrderByIsActiveDescNextDueDateAscIdDesc(Long buildingId);

    List<PreventiveSchedule> findByBuildingIdInOrderByIsActiveDescNextDueDateAscIdDesc(Collection<Long> buildingIds);

    List<PreventiveSchedule> findByBuildingIdAndIsActiveTrueOrderByNextDueDateAscIdAsc(Long buildingId);

    List<PreventiveSchedule> findByIsActiveTrueAndNextDueDateLessThanEqualOrderByNextDueDateAscIdAsc(LocalDate date);
}
