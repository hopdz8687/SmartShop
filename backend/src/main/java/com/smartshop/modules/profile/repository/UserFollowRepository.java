package com.smartshop.modules.profile.repository;

import com.smartshop.modules.profile.entity.UserFollow;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserFollowRepository extends JpaRepository<UserFollow, Long> {

    long countByFollowingUserId(Long followingUserId);

    long countByFollowerUserId(Long followerUserId);

    boolean existsByFollowerUserIdAndFollowingUserId(Long followerUserId, Long followingUserId);
}
