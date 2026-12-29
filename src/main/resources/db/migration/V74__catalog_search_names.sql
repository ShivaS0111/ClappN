-- Optional alternate names, spellings and other-language names for catalog search.
-- Existing rows keep null. utf8mb4 tables already store these names.

ALTER TABLE business_product
    ADD COLUMN search_names JSON NULL;

ALTER TABLE business_service
    ADD COLUMN search_names JSON NULL;

ALTER TABLE store_offered_package
    ADD COLUMN search_names JSON NULL;

ALTER TABLE store_subscription_package
    ADD COLUMN search_names JSON NULL;
