CREATE TABLE store_product_review (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    store_product_id BIGINT NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    rating INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_review_store_product FOREIGN KEY (store_product_id) REFERENCES store_offered_product(id) ON DELETE CASCADE,
    INDEX ix_review_product_date (store_product_id, created_at)
);
