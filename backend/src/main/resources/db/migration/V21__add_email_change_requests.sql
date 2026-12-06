CREATE TABLE email_change_requests (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    old_email     VARCHAR(255) NOT NULL,
    new_email     VARCHAR(255) NOT NULL,
    token_hash    CHAR(64)     NOT NULL,
    status        ENUM('PENDING', 'COMPLETED', 'CANCELLED', 'EXPIRED', 'FAILED') NOT NULL DEFAULT 'PENDING',
    expires_at    DATETIME(3)  NOT NULL,
    used_at       DATETIME(3)  NULL,
    cancelled_at  DATETIME(3)  NULL,
    created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

    CONSTRAINT uk_ecr_token_hash UNIQUE (token_hash),
    CONSTRAINT fk_ecr_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_ecr_user_status_created (user_id, status, created_at),
    INDEX idx_ecr_new_email_status (new_email, status),
    INDEX idx_ecr_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
