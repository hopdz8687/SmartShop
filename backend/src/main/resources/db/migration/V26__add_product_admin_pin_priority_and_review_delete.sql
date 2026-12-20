-- ============================================================================
-- SmartShop Database Migration V26: Admin Product & Review Management
-- (ADMIN-PRODUCT-02A)
-- Extends: products (is_pinned, priority_level, priority_until,
--          priority_updated_at, priority_updated_by)
-- Creates: product_moderation_logs
-- Extends ENUMs: reviews.status, store_reviews.status (+DELETED)
--                review_moderation_logs.action (+ADMIN_DELETE)
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

ALTER TABLE products
  ADD COLUMN is_pinned TINYINT(1) NOT NULL DEFAULT 0 AFTER status,
  ADD COLUMN priority_level INT NOT NULL DEFAULT 0 AFTER is_pinned,
  ADD COLUMN priority_until DATETIME(3) NULL AFTER priority_level,
  ADD COLUMN priority_updated_at DATETIME(3) NULL AFTER priority_until,
  ADD COLUMN priority_updated_by BIGINT NULL AFTER priority_updated_at,
  ADD KEY idx_products_feed_priority (status, deleted_at, is_pinned, priority_level, priority_until, created_at, id),
  ADD CONSTRAINT fk_products_priority_updated_by FOREIGN KEY (priority_updated_by) REFERENCES users(id),
  ADD CONSTRAINT chk_products_priority_level CHECK (priority_level >= 0 AND priority_level <= 1000);

CREATE TABLE product_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  product_name_snapshot VARCHAR(255) NOT NULL,
  actor_user_id BIGINT NOT NULL,
  action VARCHAR(40) NOT NULL,
  before_state VARCHAR(500) NULL,
  after_state VARCHAR(500) NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  KEY idx_product_mod_logs_product (product_id, created_at),
  KEY idx_product_mod_logs_actor (actor_user_id, created_at),
  CONSTRAINT fk_product_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

ALTER TABLE reviews
  MODIFY COLUMN status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE';

ALTER TABLE store_reviews
  MODIFY COLUMN status ENUM('VISIBLE','HIDDEN','DELETED') NOT NULL DEFAULT 'VISIBLE';

ALTER TABLE review_moderation_logs
  MODIFY COLUMN action ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT','ADMIN_DELETE') NOT NULL;
