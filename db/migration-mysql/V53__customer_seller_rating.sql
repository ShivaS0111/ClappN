CREATE TABLE customer_seller_rating (
    store_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    stars TINYINT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (store_id, user_id),
    CONSTRAINT ck_seller_rating_stars CHECK (stars BETWEEN 1 AND 5)
);
