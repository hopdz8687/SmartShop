-- ============================================================================
-- SmartShop Database Migration V5: VNPay Payment Transactions
-- Alters: payments.payment_method
-- Tables: payment_transactions, payment_transaction_items
-- Compatible with MySQL 8 / MariaDB (XAMPP)
-- ============================================================================

ALTER TABLE payments
  MODIFY COLUMN payment_method ENUM('COD','VNPAY') NOT NULL DEFAULT 'COD';

CREATE TABLE payment_transactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  order_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  txn_ref VARCHAR(64) NOT NULL,
  provider ENUM('VNPAY') NOT NULL DEFAULT 'VNPAY',
  amount DECIMAL(15,2) NOT NULL,
  status ENUM('PENDING','SUCCEEDED','FAILED','EXPIRED','CANCELLED','RECONCILIATION_REQUIRED','RECONCILED') NOT NULL DEFAULT 'PENDING',
  gateway_transaction_no VARCHAR(100) NULL,
  gateway_response_code VARCHAR(20) NULL,
  bank_code VARCHAR(30) NULL,
  pay_date VARCHAR(20) NULL,
  reconciliation_outcome ENUM('NONE','REFUNDED_TO_CUSTOMER','SETTLED_MANUALLY','DUPLICATE_OR_INVALID') NOT NULL DEFAULT 'NONE',
  reconciled_refund_amount DECIMAL(15,2) NULL,
  reconciliation_reference VARCHAR(120) NULL,
  reconciliation_note VARCHAR(1000) NULL,
  expires_at DATETIME(3) NOT NULL,
  paid_at DATETIME(3) NULL,
  reconciled_at DATETIME(3) NULL,
  reconciled_by_user_id BIGINT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_payment_transactions_txn_ref (txn_ref),
  KEY idx_pt_order_status (order_id, status),
  KEY idx_pt_status_expires (status, expires_at),
  KEY idx_pt_user_created (user_id, created_at),
  CONSTRAINT fk_pt_order FOREIGN KEY (order_id) REFERENCES orders(id),
  CONSTRAINT fk_pt_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_pt_reconciled_by FOREIGN KEY (reconciled_by_user_id) REFERENCES users(id),
  CONSTRAINT chk_pt_amount CHECK (amount > 0),
  CONSTRAINT chk_pt_reconciled_refund CHECK (reconciled_refund_amount IS NULL OR reconciled_refund_amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE payment_transaction_items (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  transaction_id BIGINT NOT NULL,
  seller_order_id BIGINT NOT NULL,
  payment_id BIGINT NOT NULL,
  allocated_amount DECIMAL(15,2) NOT NULL,
  UNIQUE KEY uk_pti_tx_seller_order (transaction_id, seller_order_id),
  KEY idx_pti_seller_order (seller_order_id),
  KEY idx_pti_payment (payment_id),
  CONSTRAINT fk_pti_transaction FOREIGN KEY (transaction_id) REFERENCES payment_transactions(id),
  CONSTRAINT fk_pti_seller_order FOREIGN KEY (seller_order_id) REFERENCES seller_orders(id),
  CONSTRAINT fk_pti_payment FOREIGN KEY (payment_id) REFERENCES payments(id),
  CONSTRAINT chk_pti_allocated_amount CHECK (allocated_amount >= 0)
) ENGINE=InnoDB;
