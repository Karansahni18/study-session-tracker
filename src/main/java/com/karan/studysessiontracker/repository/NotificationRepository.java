package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Notification;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserOrderByCreatedAtDescIdDesc(User user, Pageable pageable);

    long countByUserAndReadAtIsNull(User user);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.user = :user and n.readAt is null")
    int markAllRead(@Param("user") User user, @Param("now") Instant now);

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.id = :id and n.user = :user and n.readAt is null")
    int markRead(@Param("id") Long id, @Param("user") User user, @Param("now") Instant now);
}
