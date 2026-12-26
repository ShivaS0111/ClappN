-- Beneficiary logins, seat user links, and store customer-booking settings.

ALTER TABLE customers
  ADD COLUMN user_id BIGINT NULL;

ALTER TABLE customer_subscription_seat
  ADD COLUMN user_id BIGINT NULL;

ALTER TABLE store
  ADD COLUMN customer_may_choose_employee BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN customer_cancel_hours INT NOT NULL DEFAULT 2;

CREATE INDEX idx_customers_user_id ON customers (user_id);
CREATE INDEX idx_customer_subscription_seat_user_id ON customer_subscription_seat (user_id);
