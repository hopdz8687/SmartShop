package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaLinkRepository extends JpaRepository<MediaLink, Long> {

    List<MediaLink> findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
        MediaEntityType entityType,
        Long entityId
    );

    boolean existsByMediaId(Long mediaId);
}
