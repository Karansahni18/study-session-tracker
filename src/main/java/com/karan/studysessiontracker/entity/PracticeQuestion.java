package com.karan.studysessiontracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;


/** One multiple-choice question of a practice set. */
@Entity
@Table(name = "practice_question")
@Getter
@Setter
@NoArgsConstructor
public class PracticeQuestion {

    public static final String MCQ = "MCQ";
    public static final String SHORT = "SHORT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "practice_set_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private PracticeSet practiceSet;

    @Column(nullable = false)
    private int position;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(nullable = false)
    private String prompt;

    /** The answer choices as a JSON array of strings. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(nullable = false)
    private String options;

    @Column(name = "correct_index", nullable = false)
    private int correctIndex;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column
    private String explanation;

    /** What the user picked; null until answered. */
    @Column(name = "chosen_index")
    private Integer chosenIndex;

    /** MCQ (choose an option) or SHORT (write an answer). */
    @Column(name = "question_type", nullable = false, length = 10)
    private String questionType = MCQ;

    /** Short-answer questions only: the model answer the student's answer is marked against. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "expected_answer")
    private String expectedAnswer;

    /** Short-answer questions only: what the student wrote. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "answer_text")
    private String answerText;

    /** Set when the set is submitted. */
    @Column
    private Boolean correct;

    /** Short-answer questions only: one sentence from the marker. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column
    private String feedback;

    public boolean isShortAnswer() {
        return SHORT.equals(questionType);
    }
}
