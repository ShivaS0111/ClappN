-- Leave historic contacts unknown. Current customer profiles are not sale-time evidence.
ALTER TABLE orders
    ADD COLUMN billing_name VARCHAR(512),
    ADD COLUMN billing_phone VARCHAR(255),
    ADD COLUMN billing_address VARCHAR(2048),
    ADD COLUMN billing_guest BIT(1);

ALTER TABLE invoice
    ADD COLUMN billing_name VARCHAR(512),
    ADD COLUMN billing_phone VARCHAR(255),
    ADD COLUMN billing_address VARCHAR(2048),
    ADD COLUMN billing_guest BIT(1);

UPDATE invoice i JOIN orders o ON o.id = i.order_id AND o.store_id = i.store_id
SET i.billing_guest = (o.customer_id IS NULL),
    i.billing_name = IF(o.customer_id IS NULL, 'Guest Customer', CONCAT('Customer #', o.customer_id))
WHERE i.billing_name IS NULL;
