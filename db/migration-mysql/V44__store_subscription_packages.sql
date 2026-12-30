-- Store subscription packages, sold terms, seats, shared visit ledgers, and booking links.

CREATE TABLE IF NOT EXISTS store_subscription_package (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  store_id BIGINT NOT NULL,
  name VARCHAR(255) NOT NULL,
  description VARCHAR(1000) NULL,
  seat_count INT NOT NULL,
  terms_text TEXT NOT NULL,
  terms_version INT NOT NULL DEFAULT 1,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_ssp_store (store_id)
);

CREATE TABLE IF NOT EXISTS store_subscription_package_service (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  package_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  unlimited BOOLEAN NOT NULL DEFAULT FALSE,
  visit_quota INT NULL,
  UNIQUE KEY uk_ssps_pkg_svc (package_id, store_service_id),
  CONSTRAINT fk_ssps_package FOREIGN KEY (package_id) REFERENCES store_subscription_package(id)
);

CREATE TABLE IF NOT EXISTS store_subscription_package_term (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  package_id BIGINT NOT NULL,
  term_months INT NOT NULL,
  price DOUBLE NOT NULL,
  UNIQUE KEY uk_sspt_pkg_term (package_id, term_months),
  CONSTRAINT fk_sspt_package FOREIGN KEY (package_id) REFERENCES store_subscription_package(id)
);

CREATE TABLE IF NOT EXISTS customer_subscription (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  store_id BIGINT NOT NULL,
  package_id BIGINT NOT NULL,
  buyer_customer_id BIGINT NOT NULL,
  order_id BIGINT NULL,
  invoice_id BIGINT NULL,
  previous_subscription_id BIGINT NULL,
  status VARCHAR(32) NOT NULL,
  term_months INT NOT NULL,
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  terms_version INT NOT NULL,
  accepted_terms TEXT NOT NULL,
  seat_count INT NOT NULL,
  created_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_cs_store (store_id),
  INDEX idx_cs_buyer (buyer_customer_id),
  INDEX idx_cs_package (package_id)
);

CREATE TABLE IF NOT EXISTS customer_subscription_seat (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  subscription_id BIGINT NOT NULL,
  customer_id BIGINT NOT NULL,
  seat_number INT NOT NULL,
  buyer_seat BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE KEY uk_css_sub_seat (subscription_id, seat_number),
  INDEX idx_css_customer (customer_id),
  CONSTRAINT fk_css_sub FOREIGN KEY (subscription_id) REFERENCES customer_subscription(id)
);

CREATE TABLE IF NOT EXISTS customer_subscription_entitlement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  subscription_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  unlimited BOOLEAN NOT NULL DEFAULT FALSE,
  visit_quota INT NULL,
  remaining_visits INT NULL,
  UNIQUE KEY uk_cse_sub_svc (subscription_id, store_service_id),
  CONSTRAINT fk_cse_sub FOREIGN KEY (subscription_id) REFERENCES customer_subscription(id)
);

CREATE TABLE IF NOT EXISTS customer_subscription_visit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  subscription_id BIGINT NOT NULL,
  seat_id BIGINT NOT NULL,
  booking_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  status VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_csv_booking (booking_id),
  INDEX idx_csv_sub (subscription_id),
  CONSTRAINT fk_csv_sub FOREIGN KEY (subscription_id) REFERENCES customer_subscription(id)
);

ALTER TABLE booking_details
  ADD COLUMN subscription_id BIGINT NULL,
  ADD COLUMN subscription_seat_id BIGINT NULL;

ALTER TABLE order_items
  ADD COLUMN term_months INT NULL;
