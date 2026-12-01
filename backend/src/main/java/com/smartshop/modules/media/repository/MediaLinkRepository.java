package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaType;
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

    boolean existsByMediaId(Long mediaId);
}
