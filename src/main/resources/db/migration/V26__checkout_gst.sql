ALTER TABLE order_items ADD COLUMN gst_mode VARCHAR(16);
ALTER TABLE invoice
    ADD COLUMN subtotal DECIMAL(38,2),
    ADD COLUMN discount_amount DECIMAL(38,2),
    ADD COLUMN gst_amount DECIMAL(38,2),
    ADD COLUMN gst_extra DECIMAL(38,2);
ALTER TABLE invoice_item
    ADD COLUMN gst_mode VARCHAR(16),
    ADD COLUMN gst_rate DECIMAL(10,4),
    ADD COLUMN gst_amount DECIMAL(38,2),
    ADD COLUMN discount_amount DECIMAL(38,2);
