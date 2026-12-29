-- Optional prescription ID and file on an order. Stores enable prescription upload separately.
-- Existing orders keep nulls. The new switch stays off until a store turns it on.

ALTER TABLE orders
    ADD COLUMN prescription_id VARCHAR(80) NULL,
    ADD COLUMN prescription_file_url VARCHAR(255) NULL;
