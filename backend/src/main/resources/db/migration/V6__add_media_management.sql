-- ============================================================================
-- SmartShop Database Migration V6: Media Management (Cloudflare R2)
-- Creates: media_files, media_links, media_delete_outbox
-- Compatible with MySQL 8.0.16+ / MariaDB 10.2.1+ (XAMPP) / InnoDB
-- ============================================================================

CREATE TABLE media_files (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  owner_user_id BIGINT NOT NULL,
  storage_provider VARCHAR(40) NOT NULL DEFAULT 'CLOUDFLARE_R2',
  visibility VARCHAR(20) NOT NULL,
  purpose VARCHAR(40) NOT NULL,
  media_type VARCHAR(20) NOT NULL,
  storage_key VARCHAR(500) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  mime_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  checksum_sha256 CHAR(64) NULL,
  snapshot_protected BOOLEAN NOT NULL DEFAULT FALSE,
  status VARCHAR(30) NOT NULL DEFAULT 'UPLOADING',
  upload_token VARCHAR(64) NULL,
  expires_at DATETIME(3) NULL,
  deleted_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_media_files_storage_key (storage_key),
  KEY idx_media_files_status_expires (status, expires_at),
  KEY idx_media_files_owner_status_created (owner_user_id, status, created_at),
  CONSTRAINT fk_media_files_owner FOREIGN KEY (owner_user_id) REFERENCES users(id),
  CONSTRAINT chk_media_files_size CHECK (size_bytes > 0)
) ENGINE=InnoDB;

CREATE TABLE media_links (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  media_id BIGINT NOT NULL,
  entity_type VARCHAR(40) NOT NULL,
  entity_id BIGINT NOT NULL,
  display_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_media_links_target (media_id, entity_type, entity_id),
  KEY idx_media_links_entity_order (entity_type, entity_id, display_order),
  CONSTRAINT fk_media_links_media FOREIGN KEY (media_id) REFERENCES media_files(id),
  CONSTRAINT chk_media_links_order CHECK (display_order >= 0)
) ENGINE=InnoDB;

CREATE TABLE media_delete_outbox (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  media_id BIGINT NOT NULL,
  visibility VARCHAR(20) NOT NULL,
  storage_key VARCHAR(500) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  claim_token VARCHAR(64) NULL,
  locked_until DATETIME(3) NULL,
  locked_by VARCHAR(100) NULL,
  last_error VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_media_outbox_media (media_id),
  KEY idx_media_outbox_pending (status, next_retry_at),
  KEY idx_media_outbox_processing_lease (status, locked_until),
  CONSTRAINT fk_media_outbox_media FOREIGN KEY (media_id) REFERENCES media_files(id),
  CONSTRAINT chk_media_outbox_retry CHECK (retry_count >= 0)
) ENGINE=InnoDB;
