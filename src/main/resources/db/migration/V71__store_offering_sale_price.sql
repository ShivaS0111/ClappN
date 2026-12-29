-- Copy catalog amounts onto offerings that still have no stored selling price.
-- Sales then read the offering price. Lot prices stay first when a store uses lots.

SET @next_price_id := (SELECT COALESCE(MAX(id), 0) FROM store_item_price);

INSERT INTO store_item_price (
    id, created_at, created_by, currency, item_id, item_type, min_quantity,
    override_type, price, status, updated_at, valid_from, valid_to
)
SELECT
    (@next_price_id := @next_price_id + 1),
    NOW(6),
    0,
    NULL,
    offering.id,
    3,
    1,
    'DEFAULT',
    catalog.amount,
    1,
    NOW(6),
    NOW(6),
    NULL
FROM store_offered_product offering
JOIN business_product catalog ON catalog.id = offering.business_product_id
WHERE catalog.amount IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM store_item_price price
      WHERE price.item_id = offering.id
        AND price.item_type = 3
        AND price.status = 1
        AND (price.valid_to IS NULL OR price.valid_to > NOW(6))
  );

INSERT INTO store_item_price (
    id, created_at, created_by, currency, item_id, item_type, min_quantity,
    override_type, price, status, updated_at, valid_from, valid_to
)
SELECT
    (@next_price_id := @next_price_id + 1),
    NOW(6),
    0,
    NULL,
    offering.id,
    1,
    1,
    'DEFAULT',
    catalog.amount,
    1,
    NOW(6),
    NOW(6),
    NULL
FROM store_offered_service offering
JOIN business_service catalog ON catalog.id = offering.business_service_id
WHERE catalog.amount IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM store_item_price price
      WHERE price.item_id = offering.id
        AND price.item_type = 1
        AND price.status = 1
        AND (price.valid_to IS NULL OR price.valid_to > NOW(6))
  );

UPDATE store_item_price_seq
SET next_val = GREATEST(COALESCE(next_val, 1), (SELECT COALESCE(MAX(id), 0) + 1 FROM store_item_price));
