package com.barilog.repositories;

import com.barilog.entities.MaintenanceTicketPhotoData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MaintenanceTicketPhotoDataRepository extends JpaRepository<MaintenanceTicketPhotoData, Long> {
}
