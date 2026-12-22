package com.barilog.repositories;

import com.barilog.entities.CommunityDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CommunityDecisionRepository extends JpaRepository<CommunityDecision, Long> {

    List<CommunityDecision> findByBuildingIdOrderByMeetingDateDescIdDesc(Long buildingId);

    List<CommunityDecision> findByBuildingIdInOrderByMeetingDateDescIdDesc(Collection<Long> buildingIds);
}
