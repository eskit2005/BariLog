package com.barilog.repositories;

import com.barilog.entities.Notification;
import com.barilog.entities.NotificationCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    List<Notification> findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(Long userId);

    List<Notification> findByUserIdAndCategoryOrderByCreatedAtDescIdDesc(Long userId, NotificationCategory category);

    long countByUserIdAndIsReadFalse(Long userId);

    boolean existsByUserIdAndReferenceKey(Long userId, String referenceKey);
}
