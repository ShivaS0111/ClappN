ALTER TABLE invoice_item
    ADD COLUMN item_type BIGINT NULL,
    ADD COLUMN item_name VARCHAR(255) NULL;
