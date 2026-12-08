package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Task;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    @EntityGraph(attributePaths = "subject")
    List<Task> findByUserOrderBySortOrderAscIdAsc(User user);

    long countByUser(User user);

    /** Every task that could need a reminder: reminders on, a due time set, owner still active. */
    @Query("""
            select t from Task t join fetch t.user u
            where t.reminderEnabled = true and t.dueTime is not null
              and u.status = com.karan.studysessiontracker.entity.AccountStatus.ACTIVE
            """)
    List<Task> findReminderCandidates();
}
