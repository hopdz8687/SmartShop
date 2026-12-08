package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface MediaLinkRepository extends JpaRepository<MediaLink, Long> {

    List<MediaLink> findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
        MediaEntityType entityType,
        Long entityId
    );

    List<MediaLink> findByEntityTypeAndEntityIdAndMediaIdIn(
        MediaEntityType entityType,
        Long entityId,
        Collection<Long> mediaIds
    );

    List<MediaLink> findByMediaIdAndEntityType(Long mediaId, MediaEntityType entityType);

    List<MediaLink> findByEntityTypeAndEntityIdIn(MediaEntityType entityType, Collection<Long> entityIds);

    @Query("""
        SELECT DISTINCT ml.entityId FROM MediaLink ml
        WHERE ml.entityType = com.smartshop.modules.media.entity.MediaEntityType.MESSAGE
          AND ml.entityId IN (
              SELECT m.id FROM Message m WHERE m.conversation.id = :conversationId
          )
        ORDER BY ml.entityId ASC
        """)
    List<Long> findChatMediaMessageIdsByConversationId(@Param("conversationId") Long conversationId);

    long countByEntityTypeAndEntityId(MediaEntityType entityType, Long entityId);

    @Query("""
        SELECT ml FROM MediaLink ml
        JOIN FETCH ml.media m
        WHERE ml.entityType = :entityType
          AND ml.entityId = :entityId
          AND m.visibility = :visibility
          AND m.purpose = :purpose
          AND m.status = :status
          AND m.owner.id = :ownerUserId
        ORDER BY ml.displayOrder ASC, m.id ASC
        """)
    List<MediaLink> findValidReturnEvidenceLinks(
        @Param("entityType") MediaEntityType entityType,
        @Param("entityId") Long entityId,
        @Param("visibility") MediaVisibility visibility,
        @Param("purpose") MediaPurpose purpose,
        @Param("status") MediaStatus status,
        @Param("ownerUserId") Long ownerUserId
    );

    @Query("""
        SELECT COUNT(ml) FROM MediaLink ml
        WHERE ml.entityType = :entityType
          AND ml.entityId = :entityId
          AND ml.media.purpose = :purpose
          AND ml.media.mediaType = :mediaType
        """)
    long countByEntityAndPurposeAndMediaType(
        @Param("entityType") MediaEntityType entityType,
        @Param("entityId") Long entityId,
        @Param("purpose") MediaPurpose purpose,
        @Param("mediaType") MediaType mediaType
    );

    @Query("""
        SELECT ml FROM MediaLink ml
        JOIN FETCH ml.media m
        WHERE ml.entityType = :entityType
          AND ml.entityId = :entityId
          AND m.visibility = :visibility
          AND m.purpose = :purpose
          AND m.status = :status
        ORDER BY ml.displayOrder ASC, ml.id ASC
        """)
    List<MediaLink> findEntityMediaLinks(
        @Param("entityType") MediaEntityType entityType,
        @Param("entityId") Long entityId,
        @Param("visibility") MediaVisibility visibility,
        @Param("purpose") MediaPurpose purpose,
        @Param("status") MediaStatus status
    );

    @Query("""
        SELECT ml FROM MediaLink ml
        JOIN FETCH ml.media m
        WHERE ml.entityType = :entityType
          AND ml.entityId IN :entityIds
          AND m.visibility = :visibility
          AND m.purpose = :purpose
          AND m.status = :status
        ORDER BY ml.entityId ASC, ml.displayOrder ASC, ml.id ASC
        """)
    List<MediaLink> findEntityMediaLinksByEntityIds(
        @Param("entityType") MediaEntityType entityType,
        @Param("entityIds") Collection<Long> entityIds,
        @Param("visibility") MediaVisibility visibility,
        @Param("purpose") MediaPurpose purpose,
        @Param("status") MediaStatus status
    );

    @Query("""
        SELECT ml.entityId, COUNT(ml)
        FROM MediaLink ml
        WHERE ml.entityType = :entityType
          AND ml.entityId IN :entityIds
          AND ml.media.visibility = :visibility
          AND ml.media.purpose = :purpose
          AND ml.media.status = :status
        GROUP BY ml.entityId
        """)
    List<Object[]> countEntityMediaLinksByEntityIds(
        @Param("entityType") MediaEntityType entityType,
        @Param("entityIds") Collection<Long> entityIds,
        @Param("visibility") MediaVisibility visibility,
        @Param("purpose") MediaPurpose purpose,
        @Param("status") MediaStatus status
    );

    boolean existsByMediaId(Long mediaId);

    List<MediaLink> findByMediaIdOrderByIdAsc(Long mediaId);
}
