package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.NotificationLog;
import com.karan.studysessiontracker.entity.Task;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    boolean existsByTaskAndForDateAndChannel(Task task, LocalDate forDate, String channel);
}
