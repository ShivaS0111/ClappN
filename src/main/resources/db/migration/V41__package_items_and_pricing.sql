-- Package line items with quantity, expiry, calculated totals, and price-review notices.

ALTER TABLE store_offered_package
  ADD COLUMN expires_at DATE NULL,
  ADD COLUMN suggested_price DOUBLE NULL,
  ADD COLUMN purchase_cost DOUBLE NULL,
  ADD COLUMN total_mrp DOUBLE NULL,
  ADD COLUMN total_selling_price DOUBLE NULL,
  ADD COLUMN price_review_required TINYINT(1) NOT NULL DEFAULT 0,
  ADD COLUMN price_notice VARCHAR(500) NULL;

CREATE TABLE IF NOT EXISTS store_offered_package_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  package_id BIGINT NOT NULL,
  item_type VARCHAR(16) NOT NULL,
  item_id BIGINT NOT NULL,
  quantity INT NOT NULL,
  UNIQUE KEY uk_sop_item (package_id, item_type, item_id),
  CONSTRAINT fk_sop_item_package FOREIGN KEY (package_id) REFERENCES store_offered_package(id) ON DELETE CASCADE
);

INSERT INTO store_offered_package_item (package_id, item_type, item_id, quantity)
SELECT package_id, 'PRODUCT', store_product_id, 1
FROM store_offered_package_products;

INSERT INTO store_offered_package_item (package_id, item_type, item_id, quantity)
SELECT package_id, 'SERVICE', store_service_id, 1
FROM store_offered_package_services;
