CREATE TABLE service_add_on (
    store_id BIGINT NOT NULL,
    parent_id BIGINT NOT NULL,
    extra_id BIGINT NOT NULL,
    price DECIMAL(12,2) NOT NULL,
    PRIMARY KEY (store_id, parent_id, extra_id),
    FOREIGN KEY (parent_id) REFERENCES store_offered_service(id) ON DELETE CASCADE,
    FOREIGN KEY (extra_id) REFERENCES store_offered_service(id) ON DELETE CASCADE,
    CHECK (parent_id <> extra_id AND price > 0)
);
