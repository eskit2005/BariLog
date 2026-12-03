package com.barilog.repositories;

import com.barilog.entities.FinancialApprovalStatus;
import com.barilog.entities.FinancialRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface FinancialRecordRepository extends JpaRepository<FinancialRecord, Long> {

    List<FinancialRecord> findByBuildingIdAndApprovalStatusOrderByEntryDateDescIdDesc(
            Long buildingId,
            FinancialApprovalStatus approvalStatus
    );

    List<FinancialRecord> findByBuildingIdAndApprovalStatusAndRecordMonthBetweenOrderByEntryDateDescIdDesc(
            Long buildingId,
            FinancialApprovalStatus approvalStatus,
            LocalDate startMonth,
            LocalDate endMonth
    );

    List<FinancialRecord> findByBuildingIdOrderByEntryDateDescIdDesc(Long buildingId);
}
