CREATE TABLE store_followers (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    store_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT fk_store_followers_store FOREIGN KEY (store_id) REFERENCES stores(id),
    CONSTRAINT fk_store_followers_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uk_store_followers_store_user UNIQUE (store_id, user_id),
    INDEX idx_store_followers_store_id (store_id),
    INDEX idx_store_followers_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
