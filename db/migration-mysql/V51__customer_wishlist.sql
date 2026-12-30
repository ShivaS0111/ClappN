CREATE TABLE customer_wishlist (
    user_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    item_kind VARCHAR(12) NOT NULL,
    offering_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, store_id, item_kind, offering_id)
);
