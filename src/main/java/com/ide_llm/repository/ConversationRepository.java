package com.ide_llm.repository;

import com.ide_llm.model.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByOrderByUpdatedAtDesc();
    boolean existsByConversationId(String conversationId);
    Conversation findByConversationId(String conversationId);
}
