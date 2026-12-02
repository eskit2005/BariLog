package com.barilog.repositories;

import com.barilog.entities.TenancyAgreement;
import com.barilog.entities.TenancyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TenancyAgreementRepository extends JpaRepository<TenancyAgreement, Long> {

    List<TenancyAgreement> findByBuildingIdOrderByCreatedAtDescIdDesc(Long buildingId);

    List<TenancyAgreement> findByBuildingIdAndStatusOrderByCreatedAtDescIdDesc(Long buildingId, TenancyStatus status);

    List<TenancyAgreement> findByApartmentIdOrderByCreatedAtDescIdDesc(Long apartmentId);

    List<TenancyAgreement> findByResidentProfileIdOrderByCreatedAtDescIdDesc(Long residentProfileId);

    Optional<TenancyAgreement> findByApartmentIdAndStatus(Long apartmentId, TenancyStatus status);

    boolean existsByApartmentIdAndStatus(Long apartmentId, TenancyStatus status);
}
