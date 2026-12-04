package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialPostShare;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SocialPostShareRepository extends JpaRepository<SocialPostShare, Long> {

    long countByPostId(Long postId);
}
