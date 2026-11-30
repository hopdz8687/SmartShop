-- ============================================================================
-- SmartShop Database Migration V2: Voucher Foundation
-- Tables: vouchers, voucher_usages
-- Compatible with MySQL 8 / MariaDB (XAMPP)
-- ============================================================================

CREATE TABLE vouchers (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(40) NOT NULL,
  name VARCHAR(150) NOT NULL,
  description VARCHAR(500),
  scope_type ENUM('STORE','PLATFORM','SHIPPING') NOT NULL,
  store_id BIGINT NULL,
  discount_type ENUM('FIXED_AMOUNT','PERCENTAGE') NOT NULL,
  discount_value DECIMAL(15,2) NOT NULL,
  max_discount_amount DECIMAL(15,2) NULL,
  min_order_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  usage_limit INT NULL,
  used_count INT NOT NULL DEFAULT 0,
  usage_limit_per_user INT NOT NULL DEFAULT 1,
  start_at DATETIME(3) NOT NULL,
  end_at DATETIME(3) NOT NULL,
  status ENUM('ACTIVE','INACTIVE') NOT NULL DEFAULT 'ACTIVE',
  created_by_user_id BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_vouchers_code (code),
  KEY idx_vouchers_scope_status_time (scope_type, status, start_at, end_at),
  KEY idx_vouchers_store_status_time (store_id, status, start_at, end_at),
  KEY idx_vouchers_status_end (status, end_at),
  CONSTRAINT fk_vouchers_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_vouchers_created_by FOREIGN KEY (created_by_user_id) REFERENCES users(id),
  CONSTRAINT chk_vouchers_scope_store CHECK (
    (scope_type = 'STORE' AND store_id IS NOT NULL)
    OR (scope_type IN ('PLATFORM','SHIPPING') AND store_id IS NULL)
  ),
  CONSTRAINT chk_vouchers_discount_value CHECK (
    discount_value > 0
    AND (discount_type <> 'PERCENTAGE' OR discount_value <= 100)
  ),
  CONSTRAINT chk_vouchers_amounts CHECK (
    min_order_amount >= 0
    AND (max_discount_amount IS NULL OR max_discount_amount > 0)
  ),
  CONSTRAINT chk_vouchers_usage CHECK (
    (usage_limit IS NULL OR usage_limit > 0)
    AND used_count >= 0
    AND usage_limit_per_user > 0
  ),
  CONSTRAINT chk_vouchers_dates CHECK (end_at > start_at)
) ENGINE=InnoDB;

CREATE TABLE voucher_usages (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  voucher_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  seller_order_id BIGINT NULL,
  voucher_code VARCHAR(40) NOT NULL,
  discount_amount DECIMAL(15,2) NOT NULL,
  status ENUM('APPLIED','RELEASED') NOT NULL DEFAULT 'APPLIED',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_voucher_usages_voucher_user_status (voucher_id, user_id, status),
  KEY idx_voucher_usages_order (order_id),
  KEY idx_voucher_usages_seller_order (seller_order_id),
  CONSTRAINT fk_voucher_usages_voucher FOREIGN KEY (voucher_id) REFERENCES vouchers(id),
  CONSTRAINT fk_voucher_usages_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_voucher_usages_order FOREIGN KEY (order_id) REFERENCES orders(id),
  CONSTRAINT fk_voucher_usages_seller_order FOREIGN KEY (seller_order_id) REFERENCES seller_orders(id),
  CONSTRAINT chk_voucher_usages_discount CHECK (discount_amount >= 0)
) ENGINE=InnoDB;
