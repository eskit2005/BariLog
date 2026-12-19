package com.barilog.repositories;

import com.barilog.entities.Quotation;
import com.barilog.entities.QuotationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuotationRepository extends JpaRepository<Quotation, Long> {

    List<Quotation> findByBuildingIdOrderByQuotationDateDescIdDesc(Long buildingId);

    List<Quotation> findByRepairJobIdOrderByQuotedAmountAscIdAsc(Long repairJobId);

    List<Quotation> findByVendorIdOrderByQuotationDateDescIdDesc(Long vendorId);

    boolean existsByRepairJobIdAndStatus(Long repairJobId, QuotationStatus status);
}
