CREATE TABLE customer_rating (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    kind VARCHAR(12) NOT NULL,
    target_id BIGINT NOT NULL,
    target_name VARCHAR(255) NOT NULL,
    stars TINYINT NOT NULL,
    comment VARCHAR(1000) NULL,
    updated_at DATETIME(6) NOT NULL,
    UNIQUE KEY uk_customer_rating (customer_id, store_id, kind, target_id),
    CONSTRAINT ck_customer_rating_stars CHECK (stars BETWEEN 1 AND 5),
    CONSTRAINT fk_customer_rating_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
);

CREATE TABLE customer_message (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    sender VARCHAR(12) NOT NULL,
    sender_user_id BIGINT NOT NULL,
    body VARCHAR(2000) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX idx_customer_message_thread (customer_id, store_id, id),
    CONSTRAINT fk_customer_message_customer FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
);
