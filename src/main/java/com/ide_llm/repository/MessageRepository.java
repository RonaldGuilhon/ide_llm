package com.ide_llm.repository;

import com.ide_llm.model.Message;
import com.ide_llm.model.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface MessageRepository extends JpaRepository<Message, Long> {
    List<Message> findByConversationOrderByTimestampAsc(Conversation conversation);

    @Transactional
    void deleteByConversation(Conversation conversation);
}
