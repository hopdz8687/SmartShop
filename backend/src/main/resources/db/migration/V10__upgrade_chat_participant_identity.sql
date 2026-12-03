-- ============================================================================
-- SmartShop Database Migration V10: MSG-02 Chat Participant Identity & Free Chat
-- Creates: conversation_participants
-- Alters: conversations, messages
-- Compatible with MariaDB 10.4.32 (XAMPP) / MySQL 8.0.16+ / InnoDB
-- ============================================================================

-- 1. Additive Schema Changes
CREATE TABLE conversation_participants (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id BIGINT NOT NULL,
  participant_slot TINYINT NOT NULL,
  identity_type VARCHAR(20) NOT NULL,
  user_id BIGINT NOT NULL,
  store_id BIGINT NULL,
  participant_key VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_conv_participant_slot (conversation_id, participant_slot),
  UNIQUE KEY uk_conv_participant_key (conversation_id, participant_key),
  KEY idx_conv_participants_user (user_id, conversation_id),
  KEY idx_conv_participants_store (store_id, conversation_id),
  CONSTRAINT fk_conv_participants_conv FOREIGN KEY (conversation_id) REFERENCES conversations(id),
  CONSTRAINT fk_conv_participants_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_conv_participants_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT chk_conv_participant_slot CHECK (participant_slot IN (1, 2)),
  CONSTRAINT chk_conv_participant_identity_type CHECK (identity_type IN ('USER', 'STORE')),
  CONSTRAINT chk_conv_participant_identity_store CHECK (
    (identity_type = 'USER' AND store_id IS NULL)
    OR (identity_type = 'STORE' AND store_id IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE conversations
  ADD COLUMN participant_pair_key VARCHAR(128) NULL AFTER store_id,
  MODIFY COLUMN customer_id BIGINT NULL,
  MODIFY COLUMN store_id BIGINT NULL;

ALTER TABLE messages
  ADD COLUMN sender_identity_type VARCHAR(20) NULL AFTER sender_id,
  ADD COLUMN sender_store_id BIGINT NULL AFTER sender_identity_type,
  ADD CONSTRAINT fk_messages_sender_store FOREIGN KEY (sender_store_id) REFERENCES stores(id);

-- 2. Backfill Existing Conversations & Participants
INSERT INTO conversation_participants (
  conversation_id,
  participant_slot,
  identity_type,
  user_id,
  store_id,
  participant_key,
  created_at
)
SELECT
  c.id,
  1,
  'USER',
  c.customer_id,
  NULL,
  CONCAT('USER:', c.customer_id),
  c.created_at
FROM conversations c
WHERE c.customer_id IS NOT NULL;

INSERT INTO conversation_participants (
  conversation_id,
  participant_slot,
  identity_type,
  user_id,
  store_id,
  participant_key,
  created_at
)
SELECT
  c.id,
  2,
  'STORE',
  s.user_id,
  c.store_id,
  CONCAT('STORE:', c.store_id),
  c.created_at
FROM conversations c
JOIN stores s ON s.id = c.store_id
WHERE c.store_id IS NOT NULL;

UPDATE conversations
SET participant_pair_key = CONCAT(
  LEAST(CONCAT('USER:', customer_id), CONCAT('STORE:', store_id)),
  '|',
  GREATEST(CONCAT('USER:', customer_id), CONCAT('STORE:', store_id))
)
WHERE participant_pair_key IS NULL
  AND customer_id IS NOT NULL
  AND store_id IS NOT NULL;

-- 3. Backfill Existing Messages (Explicit matching only, no fallback)
UPDATE messages
SET sender_identity_type = 'SYSTEM',
    sender_store_id = NULL
WHERE message_type = 'SYSTEM';

UPDATE messages m
JOIN conversations c ON c.id = m.conversation_id
JOIN stores s ON s.id = c.store_id
SET m.sender_identity_type = 'USER',
    m.sender_store_id = NULL
WHERE m.message_type <> 'SYSTEM'
  AND c.customer_id <> s.user_id
  AND m.sender_id = c.customer_id;

UPDATE messages m
JOIN conversations c ON c.id = m.conversation_id
JOIN stores s ON s.id = c.store_id
SET m.sender_identity_type = 'STORE',
    m.sender_store_id = c.store_id
WHERE m.message_type <> 'SYSTEM'
  AND c.customer_id <> s.user_id
  AND m.sender_id = s.user_id;

-- 4. Enforce Constraints (Fails fast if any backfill row remained NULL or duplicated)
ALTER TABLE conversations
  MODIFY COLUMN participant_pair_key VARCHAR(128) NOT NULL,
  ADD UNIQUE KEY uk_conversations_pair_key (participant_pair_key);

ALTER TABLE messages
  MODIFY COLUMN sender_identity_type VARCHAR(20) NOT NULL,
  ADD CONSTRAINT chk_messages_sender_identity_type CHECK (sender_identity_type IN ('USER', 'STORE', 'SYSTEM'));
