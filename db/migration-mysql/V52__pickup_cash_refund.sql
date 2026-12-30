-- Only the customer checkout path can mark new pickups. Legacy notes are editable.
ALTER TABLE orders
    ADD COLUMN customer_pickup BIT(1) NOT NULL DEFAULT b'0',
    ADD COLUMN cash_refunded_at DATETIME(6) NULL,
    ADD COLUMN cash_refunded_by BIGINT NULL,
    ADD COLUMN cash_refunded_minor BIGINT NULL;
