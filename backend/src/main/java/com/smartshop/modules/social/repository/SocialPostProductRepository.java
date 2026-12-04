package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialPostProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SocialPostProductRepository extends JpaRepository<SocialPostProduct, Long> {

    List<SocialPostProduct> findByPostIdOrderByDisplayOrderAscIdAsc(Long postId);

    List<SocialPostProduct> findByPostIdInOrderByPostIdAscDisplayOrderAscIdAsc(Collection<Long> postIds);
}
