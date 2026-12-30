-- Preserve checkout allocation for reprints. Historical shares are unknown.
ALTER TABLE order_items ADD COLUMN bill_discount_share DECIMAL(19,2) NULL;
ALTER TABLE invoice_item ADD COLUMN bill_discount_share DECIMAL(19,2) NULL;
