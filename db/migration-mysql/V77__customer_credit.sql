-- Customer credit balance and ledger for POS khata sales and later repayments.
ALTER TABLE customers
    ADD COLUMN credit_balance DECIMAL(12, 2) NOT NULL DEFAULT 0;

CREATE TABLE customer_credit_entry (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    entry_type VARCHAR(16) NOT NULL,
    amount DECIMAL(12, 2) NOT NULL,
    balance_after DECIMAL(12, 2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by BIGINT NULL,
    INDEX idx_customer_credit_entry_customer (customer_id, id),
    INDEX idx_customer_credit_entry_order (order_id)
);
