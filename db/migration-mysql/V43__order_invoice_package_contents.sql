-- Snapshot the products and services included in a sold package.

ALTER TABLE order_items
  ADD COLUMN package_contents TEXT NULL;

ALTER TABLE invoice_item
  ADD COLUMN package_contents TEXT NULL;
