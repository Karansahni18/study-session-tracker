package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Problem;
import com.karan.studysessiontracker.entity.ProblemTestCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProblemTestCaseRepository extends JpaRepository<ProblemTestCase, Long> {

    List<ProblemTestCase> findByProblemOrderByPositionAsc(Problem problem);

    List<ProblemTestCase> findByProblemAndSampleTrueOrderByPositionAsc(Problem problem);

    void deleteByProblem(Problem problem);
}
