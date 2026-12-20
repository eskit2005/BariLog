package com.barilog.repositories;

import com.barilog.entities.MaintenanceStatus;
import com.barilog.entities.MaintenanceTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {

    List<MaintenanceTicket> findByRaisedByIdOrderByCreatedAtDescIdDesc(Long raisedById);

    List<MaintenanceTicket> findByBuildingIdInOrderByCreatedAtDescIdDesc(Collection<Long> buildingIds);

    List<MaintenanceTicket> findByAssignedToIdOrderByCreatedAtDescIdDesc(Long assignedToId);

    List<MaintenanceTicket> findByStatusIn(Collection<MaintenanceStatus> statuses);
}
