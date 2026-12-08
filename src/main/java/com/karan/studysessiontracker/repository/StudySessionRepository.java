package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.StudySession;
import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

public interface StudySessionRepository extends JpaRepository<StudySession, Long> {

    @EntityGraph(attributePaths = "subject")
    Page<StudySession> findByUserOrderBySessionDateDescIdDesc(User user, Pageable pageable);

    boolean existsBySubject(Subject subject);

    void deleteByUser(User user);

    long countByUser(User user);

    @EntityGraph(attributePaths = "subject")
    List<StudySession> findByUserAndSessionDateGreaterThanEqual(User user, LocalDate from);

    @Query("select coalesce(sum(s.durationMinutes), 0) from StudySession s where s.user = :user")
    long totalMinutes(@Param("user") User user);
    
}
