package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.VideoLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface VideoLikeRepository extends JpaRepository<VideoLike, Long> {

    boolean existsByVideoIdAndUserId(Long videoId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    int deleteByVideoIdAndUserId(Long videoId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VideoLike vl WHERE vl.video.id = :videoId")
    int deleteByVideoId(@Param("videoId") Long videoId);

    long countByVideoId(Long videoId);

    @Query("""
        SELECT vl.video.id, COUNT(vl.id)
        FROM VideoLike vl
        WHERE vl.video.id IN :videoIds
        GROUP BY vl.video.id
        """)
    List<Object[]> countByVideoIdIn(@Param("videoIds") Collection<Long> videoIds);

    @Query("""
        SELECT vl.video.id
        FROM VideoLike vl
        WHERE vl.user.id = :userId
          AND vl.video.id IN :videoIds
        """)
    List<Long> findLikedVideoIdsByUserIdAndVideoIdIn(
        @Param("userId") Long userId,
        @Param("videoIds") Collection<Long> videoIds
    );
}
