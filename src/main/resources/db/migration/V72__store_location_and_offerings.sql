-- Store create captures a street location plus area, city, state and country.
-- Latitude and longitude stay optional. Offering flags record products, services and packages.
-- Existing stores keep nulls until the location and offerings are filled in.

ALTER TABLE store
    ADD COLUMN area VARCHAR(120) NULL,
    ADD COLUMN city VARCHAR(120) NULL,
    ADD COLUMN state VARCHAR(120) NULL,
    ADD COLUMN latitude DOUBLE NULL,
    ADD COLUMN longitude DOUBLE NULL,
    ADD COLUMN offer_products TINYINT(1) NULL,
    ADD COLUMN offer_services TINYINT(1) NULL,
    ADD COLUMN offer_packages TINYINT(1) NULL;
