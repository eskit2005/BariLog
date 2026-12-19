package com.barilog.repositories;

import com.barilog.entities.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {

    List<Incident> findByBuildingIdInOrderByCreatedAtDescIdDesc(Collection<Long> buildingIds);

    List<Incident> findByApartmentIdInOrderByCreatedAtDescIdDesc(Collection<Long> apartmentIds);
}
