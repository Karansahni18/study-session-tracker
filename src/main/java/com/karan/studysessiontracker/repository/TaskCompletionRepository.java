package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Task;
import com.karan.studysessiontracker.entity.TaskCompletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface TaskCompletionRepository extends JpaRepository<TaskCompletion, Long> {

    boolean existsByTaskAndCompletedOn(Task task, LocalDate completedOn);

    boolean existsByTask(Task task);

    @Query("select c from TaskCompletion c where c.task in :tasks and c.completedOn >= :since")
    List<TaskCompletion> findRecent(@Param("tasks") Collection<Task> tasks, @Param("since") LocalDate since);

    @Query("select c from TaskCompletion c where c.task in :tasks")
    List<TaskCompletion> findAllFor(@Param("tasks") Collection<Task> tasks);

    @Modifying
    @Query("delete from TaskCompletion c where c.task = :task and c.completedOn = :day")
    int deleteForDay(@Param("task") Task task, @Param("day") LocalDate day);

    @Modifying
    @Query("delete from TaskCompletion c where c.task = :task")
    int deleteAllFor(@Param("task") Task task);
}
