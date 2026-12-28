CREATE TABLE serialized_item (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  store_product_id BIGINT NOT NULL,
  serial_code VARCHAR(80) NOT NULL,
  status VARCHAR(20) NOT NULL,
  reserved_until DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_serialized_business_code (business_id, serial_code),
  KEY idx_serialized_store (store_id, store_product_id, status)
);

CREATE TABLE serialized_item_event (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  item_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  event_name VARCHAR(40) NOT NULL,
  detail VARCHAR(255) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_serialized_event_item (item_id, id)
);

CREATE TABLE job_card (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  customer_id BIGINT NULL,
  booking_id BIGINT NULL,
  title VARCHAR(160) NOT NULL,
  intake_note VARCHAR(1000) NULL,
  estimate_amount DECIMAL(12,2) NULL,
  currency_code VARCHAR(8) NOT NULL DEFAULT 'INR',
  status VARCHAR(30) NOT NULL,
  customer_approved TINYINT NOT NULL DEFAULT 0,
  handover_note VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_job_card_store (store_id, status)
);

CREATE TABLE job_card_event (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  job_card_id BIGINT NOT NULL,
  status VARCHAR(30) NOT NULL,
  detail VARCHAR(500) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_job_card_event (job_card_id, id)
);

CREATE TABLE sales_quote (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  business_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  customer_id BIGINT NULL,
  quote_number VARCHAR(40) NOT NULL,
  version_no INT NOT NULL,
  status VARCHAR(30) NOT NULL,
  expires_on DATE NOT NULL,
  total_amount DECIMAL(12,2) NOT NULL,
  deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  currency_code VARCHAR(8) NOT NULL DEFAULT 'INR',
  notes VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_quote_store_number_version (store_id, quote_number, version_no),
  KEY idx_quote_store (store_id, status)
);

CREATE TABLE sales_quote_line (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  quote_id BIGINT NOT NULL,
  description VARCHAR(200) NOT NULL,
  quantity INT NOT NULL,
  unit_price DECIMAL(12,2) NOT NULL,
  KEY idx_quote_line (quote_id)
);

CREATE TABLE sales_quote_payment (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  quote_id BIGINT NOT NULL,
  kind VARCHAR(20) NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  payment_status VARCHAR(30) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_quote_payment (quote_id)
);

CREATE TABLE slot_hold (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  store_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  hold_date DATE NOT NULL,
  hold_time VARCHAR(8) NOT NULL,
  duration_minutes INT NOT NULL,
  expires_at DATETIME NOT NULL,
  KEY idx_slot_hold_store (store_id, hold_date, expires_at)
);

CREATE TABLE booking_waitlist (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  store_id BIGINT NOT NULL,
  customer_id BIGINT NULL,
  user_id BIGINT NOT NULL,
  service_id BIGINT NULL,
  requested_date DATE NOT NULL,
  requested_time VARCHAR(8) NULL,
  status VARCHAR(20) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_waitlist_store (store_id, requested_date, status)
);

CREATE TABLE customer_notification (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  store_id BIGINT NULL,
  kind VARCHAR(30) NOT NULL,
  resource_id BIGINT NULL,
  title VARCHAR(160) NOT NULL,
  detail VARCHAR(500) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'UNREAD',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_customer_notification_user (user_id, status, id)
);
