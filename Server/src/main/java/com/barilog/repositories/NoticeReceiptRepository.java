package com.barilog.repositories;

import com.barilog.entities.NoticeReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface NoticeReceiptRepository extends JpaRepository<NoticeReceipt, Long> {

    Optional<NoticeReceipt> findByNoticeIdAndUserId(Long noticeId, Long userId);

    long countByNoticeId(Long noticeId);

    List<NoticeReceipt> findByNoticeIdIn(Collection<Long> noticeIds);
}
