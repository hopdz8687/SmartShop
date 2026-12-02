package com.smartshop.modules.review.entity;

import com.smartshop.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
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
    name = "review_moderation_logs",
    indexes = {
        @Index(name = "idx_review_mod_logs_target_created", columnList = "review_type,review_id,created_at"),
        @Index(name = "idx_review_mod_logs_author_created", columnList = "target_author_user_id,created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewModerationLog {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_type", nullable = false, length = 20)
    private ReviewType reviewType;

    @Column(name = "review_id", nullable = false)
    private Long reviewId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "target_author_user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_review_mod_logs_author")
    )
    private User targetAuthorUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "report_id",
        foreignKey = @ForeignKey(name = "fk_review_mod_logs_report")
    )
    private ReviewReport report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "actor_user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_review_mod_logs_actor")
    )
    private User actorUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    private ReviewModerationAction action;

    @Column(name = "review_status_before", length = 20)
    private String reviewStatusBefore;

    @Column(name = "review_status_after", length = 20)
    private String reviewStatusAfter;

    @Column(name = "report_status_before", length = 20)
    private String reportStatusBefore;

    @Column(name = "report_status_after", length = 20)
    private String reportStatusAfter;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(APP_ZONE);
        }
    }
}
