package com.barilog.repositories;

import com.barilog.entities.Poll;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PollRepository extends JpaRepository<Poll, Long> {

    List<Poll> findByBuildingIdOrderByCreatedAtDescIdDesc(Long buildingId);

    List<Poll> findByBuildingIdInOrderByCreatedAtDescIdDesc(Collection<Long> buildingIds);
}
