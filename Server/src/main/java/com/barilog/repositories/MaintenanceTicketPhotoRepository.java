package com.barilog.repositories;

import com.barilog.entities.MaintenanceTicketPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MaintenanceTicketPhotoRepository extends JpaRepository<MaintenanceTicketPhoto, Long> {

    List<MaintenanceTicketPhoto> findByTicketIdOrderByIdAsc(Long ticketId);

    long countByTicketId(Long ticketId);

    Optional<MaintenanceTicketPhoto> findByIdAndTicketId(Long id, Long ticketId);
}
