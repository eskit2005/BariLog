package com.barilog.repositories;

import com.barilog.entities.ChargePayer;
import com.barilog.entities.ServiceCharge;
import com.barilog.entities.ServiceChargeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface ServiceChargeRepository extends JpaRepository<ServiceCharge, Long> {

    boolean existsByApartmentIdAndBillingMonthAndPayerType(
            Long apartmentId,
            LocalDate billingMonth,
            ChargePayer payerType
    );

    List<ServiceCharge> findByApartmentBuildingIdAndBillingMonthOrderByApartmentUnitNumberAsc(Long buildingId, LocalDate billingMonth);

    List<ServiceCharge> findByApartmentBuildingIdOrderByBillingMonthDescApartmentUnitNumberAsc(Long buildingId);

    List<ServiceCharge> findByApartmentCurrentResidentIdOrderByBillingMonthDesc(Long residentId);

    List<ServiceCharge> findByApartmentOwnerIdOrderByBillingMonthDesc(Long ownerId);

    List<ServiceCharge> findByStatus(ServiceChargeStatus status);
}
