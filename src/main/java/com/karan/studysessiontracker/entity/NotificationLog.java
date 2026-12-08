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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.time.LocalDate;

/** Records that a reminder for a task went out on a channel for a given day, so it is never sent twice. */
@Entity
@Table(name = "notification_log",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_log_once",
                columnNames = {"task_id", "for_date", "channel"}))
@Getter
@Setter
@NoArgsConstructor
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Task task;

    @Column(nullable = false, length = 20)
    private String channel;

    @Column(name = "for_date", nullable = false)
    private LocalDate forDate;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt = Instant.now();

    public NotificationLog(Task task, String channel, LocalDate forDate) {
        this.task = task;
        this.channel = channel;
        this.forDate = forDate;
    }
}
