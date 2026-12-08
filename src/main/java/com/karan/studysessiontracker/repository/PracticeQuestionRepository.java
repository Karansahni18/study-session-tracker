package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.PracticeQuestion;
import com.karan.studysessiontracker.entity.PracticeSet;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PracticeQuestionRepository extends JpaRepository<PracticeQuestion, Long> {

    List<PracticeQuestion> findByPracticeSetOrderByPositionAsc(PracticeSet practiceSet);
}
