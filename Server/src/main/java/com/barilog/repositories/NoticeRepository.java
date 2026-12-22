package com.barilog.repositories;

import com.barilog.entities.Notice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {

    List<Notice> findByBuildingIdOrderByCreatedAtDescIdDesc(Long buildingId);

    List<Notice> findByBuildingIdInOrderByCreatedAtDescIdDesc(Collection<Long> buildingIds);
}
