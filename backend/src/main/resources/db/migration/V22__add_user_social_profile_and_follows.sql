-- PROFILE-01: Add username & bio to users and create user_follows table

ALTER TABLE users
    ADD COLUMN username VARCHAR(50) NULL AFTER full_name,
    ADD COLUMN bio VARCHAR(500) NULL AFTER avatar_url;

UPDATE users
SET username = CONCAT('user', id)
WHERE username IS NULL OR TRIM(username) = '';

ALTER TABLE users
    MODIFY COLUMN username VARCHAR(50) NOT NULL,
    ADD CONSTRAINT uk_users_username UNIQUE (username);

CREATE TABLE user_follows (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    follower_user_id BIGINT NOT NULL,
    following_user_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT uk_user_follows_pair UNIQUE (follower_user_id, following_user_id),
    CONSTRAINT fk_user_follows_follower FOREIGN KEY (follower_user_id) REFERENCES users (id),
    CONSTRAINT fk_user_follows_following FOREIGN KEY (following_user_id) REFERENCES users (id),
    INDEX idx_user_follows_following (following_user_id, created_at, id),
    INDEX idx_user_follows_follower (follower_user_id, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
