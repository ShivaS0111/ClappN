-- Optional maximum retail price for catalog items and packaged lots.
-- Selling prices stay independent. Display uses MRP versus the current selling price.

ALTER TABLE business_product ADD COLUMN mrp FLOAT NULL;
ALTER TABLE business_service ADD COLUMN mrp FLOAT NULL;
ALTER TABLE product_lot ADD COLUMN mrp DOUBLE NULL;
