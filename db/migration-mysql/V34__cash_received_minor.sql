-- Existing paid orders have no recorded tender amount. Leave them unknown.
ALTER TABLE payment_info ADD COLUMN cash_received_minor BIGINT NULL;
