package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.PracticeSet;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface PracticeSetRepository extends JpaRepository<PracticeSet, Long> {

    @EntityGraph(attributePaths = "subject")
    List<PracticeSet> findTop30ByUserOrderByCreatedAtDescIdDesc(User user);

    long countByUserAndCreatedAtGreaterThanEqual(User user, Instant since);

    List<PracticeSet> findTop200ByUserAndCompletedAtIsNotNullOrderByCompletedAtDesc(User user);
}
