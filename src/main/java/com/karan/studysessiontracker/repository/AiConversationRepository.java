package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.AiConversation;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AiConversationRepository extends JpaRepository<AiConversation, Long> {

    @EntityGraph(attributePaths = "subject")
    List<AiConversation> findTop50ByUserOrderByUpdatedAtDescIdDesc(User user);
}
