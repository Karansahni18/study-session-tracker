package com.karan.studysessiontracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/** A coding problem solved by reading standard input and writing standard output. */
@Entity
@Table(name = "problem")
@Getter
@Setter
@NoArgsConstructor
public class Problem {

    public static final String DSA = "DSA";
    public static final String ML = "ML";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stable, URL-friendly name, e.g. "two-sum". */
    @Column(nullable = false, unique = true, length = 80)
    private String slug;

    @Column(nullable = false, length = 150)
    private String title;

    /** EASY, MEDIUM or HARD. */
    @Column(nullable = false, length = 10)
    private String difficulty;

    /** DSA (any language) or ML (Python with NumPy). */
    @Column(nullable = false, length = 10)
    private String category;

    /** Comma-separated topic tags. */
    @Column(length = 200)
    private String tags;

    /** The problem text, in Markdown. */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(nullable = false)
    private String statement;

    /** Unpublished problems are visible to admins only. */
    @Column(nullable = false)
    private boolean published = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public List<String> tagList() {
        return tags == null || tags.isBlank() ? List.of()
                : Arrays.stream(tags.split(",")).map(String::trim).filter(tag -> !tag.isEmpty()).toList();
    }
}
