CREATE TABLE employee_service_price (
  store_id BIGINT NOT NULL,
  membership_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  price DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (store_id, membership_id, store_service_id),
  KEY idx_employee_service_price_service (store_id, store_service_id)
);

ALTER TABLE booking_service ADD COLUMN staff_price DECIMAL(12,2) NULL;
