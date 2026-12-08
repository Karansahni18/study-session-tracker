package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.AiConversation;
import com.karan.studysessiontracker.entity.AiMessage;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AiMessageRepository extends JpaRepository<AiMessage, Long> {

    List<AiMessage> findByConversationOrderByIdAsc(AiConversation conversation);

    /** How many questions the user has sent since the given moment, across all their conversations. */
    @Query("""
            select count(m) from AiMessage m
            where m.conversation.user = :user and m.role = 'user' and m.createdAt >= :since
            """)
    long countUserMessagesSince(@Param("user") User user, @Param("since") Instant since);
}
