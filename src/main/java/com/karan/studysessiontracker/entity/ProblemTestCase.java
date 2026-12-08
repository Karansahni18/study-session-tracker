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

/** One input with its expected output. Sample cases are shown to the user; the others stay hidden. */
@Entity
@Table(name = "problem_test_case")
@Getter
@Setter
@NoArgsConstructor
public class ProblemTestCase {

    /**
     * Declared size of the long text columns. MySQL stores them as MEDIUMTEXT either way (see the
     * migrations); the number matters for the in-memory test database, which otherwise caps them at 32,600.
     */
    public static final int LARGE_TEXT = 1_000_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Problem problem;

    @Column(nullable = false)
    private int position;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(nullable = false, length = LARGE_TEXT)
    private String input;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "expected_output", nullable = false, length = LARGE_TEXT)
    private String expectedOutput;

    @Column(nullable = false)
    private boolean sample;

    public ProblemTestCase(Problem problem, int position, String input, String expectedOutput, boolean sample) {
        this.problem = problem;
        this.position = position;
        this.input = input;
        this.expectedOutput = expectedOutput;
        this.sample = sample;
    }
}
