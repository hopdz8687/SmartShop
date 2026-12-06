package com.smartshop.modules.profile.repository;

import com.smartshop.modules.profile.entity.UserFollow;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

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

    @Query(
        value = """
            SELECT u FROM UserFollow uf
            JOIN uf.followerUser u
            WHERE uf.followingUser.id = :targetUserId
              AND u.status = :activeStatus
              AND u.deletedAt IS NULL
            ORDER BY uf.createdAt DESC, uf.id DESC
            """,
        countQuery = """
            SELECT COUNT(uf) FROM UserFollow uf
            JOIN uf.followerUser u
            WHERE uf.followingUser.id = :targetUserId
              AND u.status = :activeStatus
              AND u.deletedAt IS NULL
            """
    )
    Page<User> findActiveFollowers(
        @Param("targetUserId") Long targetUserId,
        @Param("activeStatus") UserStatus activeStatus,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT u FROM UserFollow uf
            JOIN uf.followingUser u
            WHERE uf.followerUser.id = :targetUserId
              AND u.status = :activeStatus
              AND u.deletedAt IS NULL
            ORDER BY uf.createdAt DESC, uf.id DESC
            """,
        countQuery = """
            SELECT COUNT(uf) FROM UserFollow uf
            JOIN uf.followingUser u
            WHERE uf.followerUser.id = :targetUserId
              AND u.status = :activeStatus
              AND u.deletedAt IS NULL
            """
    )
    Page<User> findActiveFollowing(
        @Param("targetUserId") Long targetUserId,
        @Param("activeStatus") UserStatus activeStatus,
        Pageable pageable
    );

    @Query("""
        SELECT uf.followingUser.id FROM UserFollow uf
        WHERE uf.followerUser.id = :viewerUserId
          AND uf.followingUser.id IN :targetUserIds
        """)
    List<Long> findFollowingUserIdsIn(
        @Param("viewerUserId") Long viewerUserId,
        @Param("targetUserIds") Collection<Long> targetUserIds
    );
}
