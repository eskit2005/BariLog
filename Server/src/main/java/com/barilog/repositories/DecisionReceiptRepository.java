package com.barilog.repositories;

import com.barilog.entities.DecisionReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DecisionReceiptRepository extends JpaRepository<DecisionReceipt, Long> {

    Optional<DecisionReceipt> findByDecisionIdAndUserId(Long decisionId, Long userId);

    long countByDecisionId(Long decisionId);

    List<DecisionReceipt> findByDecisionIdIn(Collection<Long> decisionIds);
}
