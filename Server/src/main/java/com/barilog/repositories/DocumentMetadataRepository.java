package com.barilog.repositories;

import com.barilog.entities.DocumentMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface DocumentMetadataRepository extends JpaRepository<DocumentMetadata, Long> {

    List<DocumentMetadata> findByBuildingIdOrderByCreatedAtDesc(Long buildingId);

    List<DocumentMetadata> findByBuildingIdAndArchivedFalseOrderByCreatedAtDesc(Long buildingId);

    // Active documents that have expired or will expire on/before the cutoff
    List<DocumentMetadata> findByBuildingIdAndArchivedFalseAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
            Long buildingId, LocalDate cutoff);
}
