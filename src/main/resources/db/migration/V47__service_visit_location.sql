-- Services can be offered in store, at home, or both. Existing rows stay in-store.

ALTER TABLE business_service
  ADD COLUMN visit_location VARCHAR(16) NOT NULL DEFAULT 'STORE';

ALTER TABLE store_offered_service
  ADD COLUMN visit_location VARCHAR(16) NOT NULL DEFAULT 'STORE';
