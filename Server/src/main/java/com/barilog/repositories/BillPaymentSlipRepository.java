package com.barilog.repositories;

import com.barilog.entities.BillPaymentSlip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BillPaymentSlipRepository extends JpaRepository<BillPaymentSlip, Long> {
}
