package com.smartshop.modules.video.entity;

import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
    name = "videos",
    indexes = {
        @Index(name = "idx_videos_feed_created_id", columnList = "created_at,id"),
        @Index(name = "idx_videos_user_created_id", columnList = "user_id,created_at,id"),
        @Index(name = "idx_videos_product", columnList = "product_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Video {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_videos_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "product_id",
        foreignKey = @ForeignKey(name = "fk_videos_product")
    )
    private Product product;

    @Column(name = "caption", length = 2000)
    private String caption;

    @Column(name = "is_pinned", nullable = false)
    @Builder.Default
    private boolean pinned = false;

    @Column(name = "priority_level", nullable = false)
    @Builder.Default
    private int priorityLevel = 0;

    @Column(name = "priority_until")
    private LocalDateTime priorityUntil;

    @Column(name = "priority_updated_at")
    private LocalDateTime priorityUpdatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "priority_updated_by",
        foreignKey = @ForeignKey(name = "fk_videos_priority_updated_by")
    )
    private User priorityUpdatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now(APP_ZONE);
    }
}
