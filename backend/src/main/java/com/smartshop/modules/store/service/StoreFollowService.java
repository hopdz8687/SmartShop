package com.smartshop.modules.store.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.store.dto.StoreFollowStatusResponse;
import com.smartshop.modules.store.dto.StoreFollowerCountResponse;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreFollowerRepository;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class StoreFollowService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final StoreRepository storeRepository;
    private final StoreFollowerRepository storeFollowerRepository;
    private final UserRepository userRepository;

    public StoreFollowService(
        StoreRepository storeRepository,
        StoreFollowerRepository storeFollowerRepository,
        UserRepository userRepository
    ) {
        this.storeRepository = storeRepository;
        this.storeFollowerRepository = storeFollowerRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public StoreFollowerCountResponse getFollowerCount(Long storeId) {
        requireActivePublicStore(storeId);
        long count = storeFollowerRepository.countByStoreId(storeId);
        return StoreFollowerCountResponse.builder()
            .storeId(storeId)
            .followerCount(count)
            .build();
    }

    @Transactional(readOnly = true)
    public StoreFollowStatusResponse getFollowStatus(Long actorUserId, Long storeId) {
        requireActiveUser(actorUserId);
        requireActivePublicStore(storeId);
        boolean following = storeFollowerRepository.existsByStoreIdAndUserId(storeId, actorUserId);
        long count = storeFollowerRepository.countByStoreId(storeId);
        return StoreFollowStatusResponse.builder()
            .storeId(storeId)
            .following(following)
            .followerCount(count)
            .build();
    }

    @Transactional
    public StoreFollowStatusResponse followStore(Long actorUserId, Long storeId) {
        requireActiveUser(actorUserId);
        Store store = requireActivePublicStore(storeId);
        if (store.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_FOLLOW_OWN_STORE",
                "You cannot follow your own store"
            );
        }

        storeFollowerRepository.insertIgnore(storeId, actorUserId, LocalDateTime.now(APP_ZONE));
        long count = storeFollowerRepository.countByStoreId(storeId);
        return StoreFollowStatusResponse.builder()
            .storeId(storeId)
            .following(true)
            .followerCount(count)
            .build();
    }

    @Transactional
    public StoreFollowStatusResponse unfollowStore(Long actorUserId, Long storeId) {
        requireActiveUser(actorUserId);
        Store store = requireActivePublicStore(storeId);
        if (store.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_FOLLOW_OWN_STORE",
                "You cannot unfollow your own store"
            );
        }

        storeFollowerRepository.deleteByStoreIdAndUserId(storeId, actorUserId);
        long count = storeFollowerRepository.countByStoreId(storeId);
        return StoreFollowStatusResponse.builder()
            .storeId(storeId)
            .following(false)
            .followerCount(count)
            .build();
    }

    private Store requireActivePublicStore(Long storeId) {
        return storeRepository.findByIdAndStatusAndDeletedAtIsNull(storeId, StoreStatus.ACTIVE)
            .filter(s -> s.getUser() != null
                && s.getUser().getDeletedAt() == null
                && s.getUser().getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found"));
    }

    private void requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }
}
