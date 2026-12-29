CREATE TABLE store_delivery_rule (
    store_id BIGINT PRIMARY KEY,
    fee DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    areas JSON NULL,
    CONSTRAINT fk_delivery_rule_store FOREIGN KEY (store_id) REFERENCES store(id)
);

ALTER TABLE orders
    ADD COLUMN delivery_fee DECIMAL(12,2) NOT NULL DEFAULT 0.00;
