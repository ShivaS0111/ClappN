-- Only the customer checkout path can mark new delivery orders.
ALTER TABLE orders
    ADD COLUMN customer_delivery BIT(1) NOT NULL DEFAULT b'0';
