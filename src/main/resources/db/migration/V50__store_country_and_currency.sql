-- Legacy prices, orders and invoices were denominated in INR.
ALTER TABLE store ADD COLUMN country_code VARCHAR(2) NULL;
ALTER TABLE orders ADD COLUMN currency_code VARCHAR(3) NOT NULL DEFAULT 'INR';
ALTER TABLE invoice ADD COLUMN currency_code VARCHAR(3) NOT NULL DEFAULT 'INR';
