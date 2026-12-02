-- ============================================================================
-- SmartShop Database Migration V8: Allow NULL for review_status_before and
-- review_status_after in review_moderation_logs
-- Compatible with MySQL 8 / MariaDB 10.11
-- ============================================================================

ALTER TABLE review_moderation_logs
  MODIFY COLUMN review_status_before VARCHAR(20) NULL,
  MODIFY COLUMN review_status_after VARCHAR(20) NULL;
