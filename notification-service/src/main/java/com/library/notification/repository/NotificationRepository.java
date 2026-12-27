package com.library.notification.repository;

import com.library.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, String> {
    boolean existsBySourceEventId(String sourceEventId);

    List<Notification> findByMemberIdOrderByCreatedAtDesc(String memberId);
}
