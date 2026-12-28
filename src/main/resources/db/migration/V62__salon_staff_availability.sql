CREATE TABLE employee_shift (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  store_id BIGINT NOT NULL,
  membership_id BIGINT NOT NULL,
  weekday TINYINT NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  UNIQUE KEY uk_employee_shift (store_id, membership_id, weekday, start_time),
  KEY idx_employee_shift_store (store_id, membership_id, weekday)
);

CREATE TABLE employee_leave (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  store_id BIGINT NOT NULL,
  membership_id BIGINT NOT NULL,
  leave_date DATE NOT NULL,
  reason VARCHAR(255) NULL,
  UNIQUE KEY uk_employee_leave (store_id, membership_id, leave_date)
);

CREATE TABLE employee_service (
  store_id BIGINT NOT NULL,
  membership_id BIGINT NOT NULL,
  store_service_id BIGINT NOT NULL,
  PRIMARY KEY (store_id, membership_id, store_service_id)
);
