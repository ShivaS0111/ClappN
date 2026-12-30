-- Service minimum cost is the package analog of product purchase cost.
-- Package catalog flags choose whether a package appears as a product, a service, or a package.

ALTER TABLE business_service
  ADD COLUMN min_cost FLOAT NULL;

ALTER TABLE store_offered_package
  ADD COLUMN show_as_product TINYINT(1) NOT NULL DEFAULT 0,
  ADD COLUMN show_as_service TINYINT(1) NOT NULL DEFAULT 0,
  ADD COLUMN show_as_package TINYINT(1) NOT NULL DEFAULT 1;

UPDATE store_offered_package p
SET show_as_product = 1
WHERE EXISTS (
  SELECT 1 FROM store_offered_package_item i
  WHERE i.package_id = p.id AND i.item_type = 'PRODUCT'
);

UPDATE store_offered_package p
SET show_as_service = 1
WHERE EXISTS (
  SELECT 1 FROM store_offered_package_item i
  WHERE i.package_id = p.id AND i.item_type = 'SERVICE'
);
