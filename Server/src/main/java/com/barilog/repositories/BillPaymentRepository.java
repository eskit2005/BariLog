package com.barilog.repositories;

import com.barilog.entities.BillPayment;
import com.barilog.entities.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BillPaymentRepository extends JpaRepository<BillPayment, Long> {

    boolean existsByServiceChargeIdAndStatus(Long serviceChargeId, PaymentStatus status);

    List<BillPayment> findByServiceChargeApartmentBuildingIdAndStatusOrderBySubmittedAtAscIdAsc(
            Long buildingId,
            PaymentStatus status
    );

    Optional<BillPayment> findFirstByServiceChargeIdAndStatusOrderByIdDesc(
            Long serviceChargeId,
            PaymentStatus status
    );
}
