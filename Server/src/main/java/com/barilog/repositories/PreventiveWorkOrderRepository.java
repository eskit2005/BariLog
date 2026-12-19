package com.barilog.repositories;

import com.barilog.entities.PreventiveWorkOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface PreventiveWorkOrderRepository extends JpaRepository<PreventiveWorkOrder, Long> {

    boolean existsByScheduleIdAndScheduledDate(Long scheduleId, LocalDate scheduledDate);

    List<PreventiveWorkOrder> findByBuildingIdOrderByScheduledDateDescIdDesc(Long buildingId);

    List<PreventiveWorkOrder> findByBuildingIdInOrderByScheduledDateDescIdDesc(Collection<Long> buildingIds);

    List<PreventiveWorkOrder> findByAssignedStaffIdOrderByScheduledDateDescIdDesc(Long staffId);

    List<PreventiveWorkOrder> findByBuildingIdAndAssignedStaffIdOrderByScheduledDateDescIdDesc(
            Long buildingId,
            Long staffId
    );

    List<PreventiveWorkOrder> findByBuildingIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
            Long buildingId,
            LocalDate startDate,
            LocalDate endDate
    );

    List<PreventiveWorkOrder> findByBuildingIdInAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
            Collection<Long> buildingIds,
            LocalDate startDate,
            LocalDate endDate
    );

    List<PreventiveWorkOrder> findByAssignedStaffIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
            Long staffId,
            LocalDate startDate,
            LocalDate endDate
    );

    List<PreventiveWorkOrder> findByBuildingIdAndAssignedStaffIdAndScheduledDateBetweenOrderByScheduledDateAscIdAsc(
            Long buildingId,
            Long staffId,
            LocalDate startDate,
            LocalDate endDate
    );
}
