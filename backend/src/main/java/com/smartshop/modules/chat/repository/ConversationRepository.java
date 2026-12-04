package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.Conversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    @EntityGraph(attributePaths = {"customer", "store", "store.user"})
    Optional<Conversation> findWithParticipantsById(Long id);

    @Query(value = "SELECT * FROM conversations WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Conversation> lockByIdForUpdate(@Param("id") Long id);

    Optional<Conversation> findByParticipantPairKey(String participantPairKey);

    @Query(value = "SELECT * FROM conversations WHERE participant_pair_key = :pairKey FOR UPDATE", nativeQuery = true)
    Optional<Conversation> lockByParticipantPairKeyForUpdate(@Param("pairKey") String pairKey);

    List<Conversation> findByIdIn(List<Long> ids);

    @EntityGraph(attributePaths = {"customer", "store", "store.user"})
    Optional<Conversation> findWithParticipantsByCustomerIdAndStoreId(Long customerId, Long storeId);

    @EntityGraph(attributePaths = {"customer", "store", "store.user"})
    @Query("""
        SELECT c FROM Conversation c
        WHERE c.customer.id = :userId
           OR (c.store.user.id = :userId AND c.store.deletedAt IS NULL)
        """)
    Page<Conversation> findByMemberUserId(@Param("userId") Long userId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Conversation c
        SET c.updatedAt = :now
        WHERE c.id = :id
        """)
    int touchUpdatedAt(@Param("id") Long id, @Param("now") LocalDateTime now);
}
