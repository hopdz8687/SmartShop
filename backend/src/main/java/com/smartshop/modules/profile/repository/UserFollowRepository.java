package com.smartshop.modules.profile.repository;

import com.smartshop.modules.profile.entity.UserFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserFollowRepository extends JpaRepository<UserFollow, Long> {

    long countByFollowingUserId(Long followingUserId);

    long countByFollowerUserId(Long followerUserId);

    boolean existsByFollowerUserIdAndFollowingUserId(Long followerUserId, Long followingUserId);

    @Modifying
    @Query(
        value = """
            INSERT IGNORE INTO user_follows (follower_user_id, following_user_id, created_at)
            VALUES (:followerUserId, :followingUserId, NOW(3))
            """,
        nativeQuery = true
    )
    int insertIgnore(
        @Param("followerUserId") Long followerUserId,
        @Param("followingUserId") Long followingUserId
    );

    void deleteByFollowerUserIdAndFollowingUserId(Long followerUserId, Long followingUserId);
}
