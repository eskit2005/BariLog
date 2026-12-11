package com.barilog.repositories;

import com.barilog.entities.ApplicationStatus;
import com.barilog.entities.ListingResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ListingResponseRepository extends JpaRepository<ListingResponse, Long> {

    List<ListingResponse> findByListingIdOrderByCreatedAtAsc(Long listingId);

    long countByListingId(Long listingId);

    boolean existsByListingIdAndResponderId(Long listingId, Long responderId);

    Optional<ListingResponse> findByListingIdAndResponderId(Long listingId, Long responderId);

    Optional<ListingResponse> findFirstByListingIdAndStatus(Long listingId, ApplicationStatus status);

    // Notifications: applications received on my requests, and decisions on my applications
    List<ListingResponse> findByListingOwnerId(Long ownerId);

    List<ListingResponse> findByResponderId(Long responderId);
}
