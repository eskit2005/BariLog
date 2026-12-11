package com.barilog.repositories;

import com.barilog.entities.MarketplaceListing;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MarketplaceListingRepository extends JpaRepository<MarketplaceListing, Long> {

    List<MarketplaceListing> findByBuildingIdOrderByCreatedAtDesc(Long buildingId);

    // Notifications: my furniture items that someone has booked
    List<MarketplaceListing> findByOwnerIdAndBookedAtIsNotNull(Long ownerId);

    // Notifications: furniture I booked (to tell me when it is marked sold)
    List<MarketplaceListing> findByBookedById(Long userId);

    // Notifications: listings posted in the buildings I live in
    List<MarketplaceListing> findByBuildingIdIn(Collection<Long> buildingIds);
}
