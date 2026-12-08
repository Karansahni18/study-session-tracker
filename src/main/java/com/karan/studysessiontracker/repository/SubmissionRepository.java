package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Problem;
import com.karan.studysessiontracker.entity.Submission;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    List<Submission> findTop20ByUserAndProblemOrderByCreatedAtDescIdDesc(User user, Problem problem);

    @Query("select distinct s.problem.id from Submission s where s.user = :user and s.verdict = 'ACCEPTED'")
    Set<Long> findSolvedProblemIds(@Param("user") User user);

    @Query("select distinct s.problem.id from Submission s where s.user = :user")
    Set<Long> findAttemptedProblemIds(@Param("user") User user);
}
